package dev.k770.nativeui.imaging;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** Main-thread facade. Each open owns its own camera, streams and outstanding callbacks. */
final class CameraSession {
    interface Listener {
        void ready(CameraConfig.Caps caps);
        void failed(String reason);
        void saved(Uri uri);
        void recording();
        void stopped();
    }

    // One looper for all opens, including late onOpened callbacks after an Activity
    // has paused. Quitting the looper on pause would strand those devices.
    private static final Handler CAMERA;
    static {
        HandlerThread thread = new HandlerThread("Sony Camera2");
        thread.start();
        CAMERA = new Handler(thread.getLooper());
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Activity activity;
    private final TextureView texture;
    private final Listener listener;
    private volatile Open current;
    private Size previewSize;
    private int sensorAngle;

    CameraSession(Activity activity, TextureView texture, Listener listener) {
        this.activity = activity;
        this.texture = texture;
        this.listener = listener;
    }

    void open(CameraConfig config) {
        close();
        SurfaceTexture surface = texture.getSurfaceTexture();
        if (surface == null) {
            listener.failed("Preview unavailable");
            return;
        }
        Open next = new Open(surface, config.copy());
        current = next;
        CAMERA.post(next::connect);
    }

    void close() {
        Open old = current;
        current = null;
        previewSize = null;
        if (old != null) CAMERA.postAtFrontOfQueue(old::release);
    }

    void update(CameraConfig config) {
        Open target = current;
        if (target == null) return;
        CameraConfig copy = config.copy();
        CAMERA.post(() -> target.update(copy));
    }

    void focus() {
        Open target = current;
        if (target != null) CAMERA.post(target::focus);
    }

    void capture() {
        Open target = current;
        int display = rotation();
        if (target != null) CAMERA.post(() -> target.capture(display));
    }

    void startVideo() {
        Open target = current;
        int display = rotation();
        if (target != null) CAMERA.post(() -> target.startVideo(display));
    }

    void stopVideo() {
        Open target = current;
        if (target != null) CAMERA.post(target::stopVideo);
    }

    @SuppressWarnings("deprecation") // Works on API 26 and later.
    private int rotation() {
        return activity.getWindowManager().getDefaultDisplay().getRotation() * 90;
    }

    void transform() {
        int w = texture.getWidth(), h = texture.getHeight();
        if (previewSize == null || w == 0 || h == 0) return;
        // TextureView already applies the camera producer's sensor transform and
        // mirror. Undo its stretch, compensate display rotation and centre crop.
        boolean swap = sensorAngle % 180 != 0;
        float pw = swap ? previewSize.getHeight() : previewSize.getWidth();
        float ph = swap ? previewSize.getWidth() : previewSize.getHeight();
        int display = rotation();
        float scale = display % 180 == 0 ? Math.max(w / pw, h / ph) : Math.max(w / ph, h / pw);
        Matrix matrix = new Matrix();
        matrix.setScale(pw / w, ph / h, w / 2f, h / 2f);
        matrix.postRotate(-display, w / 2f, h / 2f);
        matrix.postScale(scale, scale, w / 2f, h / 2f);
        texture.setTransform(matrix);
    }

    /** All mutable state below belongs to CAMERA. Open identity also gates main callbacks. */
    private final class Open extends CameraDevice.StateCallback {
        final SurfaceTexture textureSurface;
        final CameraConfig.Caps caps = new CameraConfig.Caps();
        CameraConfig config;
        CameraControls controls;
        Size preview;
        Surface viewfinder, recorder;
        CameraDevice device;
        CameraCaptureSession session;
        ImageReader jpeg;
        CameraMovie movie;
        boolean recording, released;
        int stream;
        Shot shot;

        Open(SurfaceTexture surface, CameraConfig config) {
            textureSurface = surface;
            this.config = config;
        }

        boolean active() { return current == this && !released; }

        void post(Runnable action) {
            main.post(() -> { if (current == this) action.run(); });
        }

        void fail(String message) {
            post(() -> listener.failed(message));
        }

        void fatal(String message) {
            if (!active()) return;
            release();
            post(() -> {
                current = null;
                previewSize = null;
                listener.failed(message);
            });
        }

        final Runnable timeout = () -> {
            if (movie != null) videoFailed();
            else fatal("Camera timed out");
        };

        @SuppressLint("MissingPermission") // The activity owns runtime permission requests.
        void connect() {
            if (!active()) return;
            try {
                CameraManager manager = activity.getSystemService(CameraManager.class);
                String selected = null;
                CameraCharacteristics lens = null;
                int priority = -1;
                int wanted = config.front ? CameraCharacteristics.LENS_FACING_FRONT
                        : CameraCharacteristics.LENS_FACING_BACK;
                for (String id : manager.getCameraIdList()) {
                    CameraCharacteristics candidate = manager.getCameraCharacteristics(id);
                    Integer facing = candidate.get(CameraCharacteristics.LENS_FACING);
                    boolean front = Integer.valueOf(CameraCharacteristics.LENS_FACING_FRONT).equals(facing);
                    boolean back = Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(facing);
                    caps.front |= front;
                    caps.back |= back;
                    int rank = facing != null && facing == wanted ? 2 : (front || back ? 1 : 0);
                    if (rank > priority) {
                        priority = rank;
                        selected = id;
                        lens = candidate;
                    }
                }
                if (lens == null) { fatal("Camera unavailable"); return; }
                controls = new CameraControls(lens, caps, config.video);
                StreamConfigurationMap map = lens.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                if (map == null) { fatal("No camera streams"); return; }
                Size[] previews = map.getOutputSizes(SurfaceTexture.class);
                Size[] movies = map.getOutputSizes(MediaRecorder.class);
                Size video = CameraControls.video(movies, previews);
                if (video != null) {
                    // Pack width and height in two 16-bit fields. Only offer actual camera outputs.
                    java.util.TreeSet<Integer> sizes = new java.util.TreeSet<>();
                    for (Size size : movies) {
                        int w = size.getWidth(), h = size.getHeight();
                        if (w > 1280 || h > 720 || ((w | h) & 1) != 0) continue;
                        int value = (w << 16) | h;
                        sizes.add(value);
                        if (config.videoSize == value) video = size;
                    }
                    caps.videoSizes = new int[sizes.size()];
                    int i = 0;
                    for (int value : sizes) caps.videoSizes[i++] = value;
                }
                caps.video = video != null;
                Size output = config.video ? video
                        : CameraControls.photo(map.getOutputSizes(ImageFormat.JPEG), config.size);
                if (output == null) { fatal(config.video ? "Video unavailable" : "Photo unavailable"); return; }
                preview = CameraControls.preview(previews, output);
                if (preview == null) { fatal("Preview unavailable"); return; }
                caps.width = output.getWidth();
                caps.height = output.getHeight();
                config.constrain(caps);
                if (!active()) return;
                textureSurface.setDefaultBufferSize(preview.getWidth(), preview.getHeight());
                viewfinder = new Surface(textureSurface);
                if (!config.video) {
                    jpeg = ImageReader.newInstance(caps.width, caps.height, ImageFormat.JPEG, 2);
                    jpeg.setOnImageAvailableListener(this::savePhoto, CAMERA);
                }
                if (!active()) return;
                CAMERA.postDelayed(timeout, 10000);
                manager.openCamera(selected, this, CAMERA);
            } catch (SecurityException denied) {
                fatal("Camera permission denied");
            } catch (CameraAccessException | RuntimeException unavailable) {
                fatal("Camera unavailable");
            }
        }

        @Override public void onOpened(CameraDevice camera) {
            if (!active()) { camera.close(); return; }
            device = camera;
            configure();
        }

        @Override public void onDisconnected(CameraDevice camera) {
            if (camera != device) camera.close();
            fatal("Camera disconnected");
        }

        @Override public void onError(CameraDevice camera, int error) {
            if (camera != device) camera.close();
            fatal("Camera unavailable (" + error + ")");
        }

        @SuppressWarnings("deprecation") // Handler-based sessions are available from API 21.
        void configure() {
            if (!active()) return;
            closeStream();
            int token = stream;
            CAMERA.postDelayed(timeout, 10000);
            try {
                List<Surface> outputs = new ArrayList<>();
                outputs.add(viewfinder);
                if (jpeg != null) outputs.add(jpeg.getSurface());
                if (recorder != null) outputs.add(recorder);
                device.createCaptureSession(outputs, new CameraCaptureSession.StateCallback() {
                    @Override public void onConfigured(CameraCaptureSession value) {
                        if (!active() || token != stream) { value.close(); return; }
                        CAMERA.removeCallbacks(timeout);
                        session = value;
                        try {
                            repeat();
                            if (!active()) return;
                            if (movie == null) {
                                ready();
                            } else {
                                movie.start();
                                if (!active()) { release(); return; }
                                recording = true;
                                post(listener::recording);
                            }
                        } catch (CameraAccessException | RuntimeException failure) {
                            streamFailed();
                        }
                    }

                    @Override public void onConfigureFailed(CameraCaptureSession value) {
                        value.close();
                        if (active() && token == stream) streamFailed();
                    }
                }, CAMERA);
            } catch (CameraAccessException | RuntimeException failure) {
                streamFailed();
            }
        }

        void ready() {
            post(() -> {
                previewSize = preview;
                sensorAngle = controls.sensorAngle;
                transform();
                listener.ready(caps);
            });
        }

        void streamFailed() {
            if (movie != null) videoFailed();
            else fatal("Preview unavailable");
        }

        CaptureRequest.Builder previewRequest() throws CameraAccessException {
            int template = recorder == null ? CameraDevice.TEMPLATE_PREVIEW : CameraDevice.TEMPLATE_RECORD;
            CaptureRequest.Builder builder = device.createCaptureRequest(template);
            builder.addTarget(viewfinder);
            if (recorder != null) builder.addTarget(recorder);
            controls.apply(builder, config);
            return builder;
        }

        void repeat() throws CameraAccessException {
            session.setRepeatingRequest(previewRequest().build(), null, CAMERA);
        }

        void update(CameraConfig next) {
            if (!active()) return;
            if (shot != null) {
                shot.pending = next;
                return;
            }
            next.constrain(caps);
            config = next;
            if (session == null) return;
            try {
                repeat();
            } catch (CameraAccessException | RuntimeException failed) {
                // A shutter command can already be queued behind this update.
                // Never fall back to the previous microphone preference.
                fatal("Setting unavailable");
            }
        }

        final Runnable unlock = this::cancelFocus;

        void cancelFocus() {
            CAMERA.removeCallbacks(unlock);
            if (!active() || session == null || !caps.focus) return;
            try {
                CaptureRequest.Builder request = previewRequest();
                request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
                session.capture(request.build(), null, CAMERA);
            } catch (CameraAccessException | RuntimeException ignored) {
                // A stream may already be closing.
            }
        }

        void focus() {
            if (!active() || session == null || shot != null || !caps.focus) return;
            try {
                cancelFocus();
                CaptureRequest.Builder request = previewRequest();
                request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START);
                session.capture(request.build(), null, CAMERA);
                CAMERA.postDelayed(unlock, 3000);
            } catch (CameraAccessException | RuntimeException failed) {
                fail("Focus unavailable");
            }
        }

        void capture(int display) {
            if (!active() || shot != null) return;
            if (session == null || jpeg == null) { fail("Photo unavailable"); return; }
            CAMERA.removeCallbacks(unlock);
            shot = new Shot(controls.orientation(display));
            shot.begin();
        }

        // Keep only one JPEG in flight. Some cameras never report AF or AE
        // convergence, so metering has a bounded fallback to the current exposure.
        final class Shot extends CameraCaptureSession.CaptureCallback {
            final int rotation;
            final Runnable fallback = this::expose;
            CameraConfig pending;
            boolean exposed;

            Shot(int rotation) { this.rotation = rotation; }

            void begin() {
                if (!caps.focus && config.flash == 0) { expose(); return; }
                try {
                    CaptureRequest.Builder request = previewRequest();
                    if (caps.focus) request.set(CaptureRequest.CONTROL_AF_TRIGGER,
                            CaptureRequest.CONTROL_AF_TRIGGER_START);
                    if (config.flash != 0) request.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                            CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_START);
                    session.capture(request.build(), this, CAMERA);
                    session.setRepeatingRequest(previewRequest().build(), this, CAMERA);
                    CAMERA.postDelayed(fallback, 1800);
                } catch (CameraAccessException | RuntimeException failed) {
                    expose();
                }
            }

            @Override public void onCaptureCompleted(CameraCaptureSession value, CaptureRequest request,
                                                     TotalCaptureResult result) {
                if (!active() || shot != this || exposed) return;
                Integer af = result.get(CaptureResult.CONTROL_AF_STATE);
                Integer ae = result.get(CaptureResult.CONTROL_AE_STATE);
                if (caps.focus && af != null && af != CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED
                        && af != CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED) return;
                if (config.flash != 0 && ae != null && (ae == CaptureResult.CONTROL_AE_STATE_PRECAPTURE
                        || ae == CaptureResult.CONTROL_AE_STATE_SEARCHING)) return;
                expose();
            }

            void expose() {
                if (!active() || shot != this || exposed) return;
                exposed = true;
                CAMERA.removeCallbacks(fallback);
                try {
                    repeat();
                    CaptureRequest.Builder still = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                    still.addTarget(jpeg.getSurface());
                    controls.apply(still, config);
                    still.set(CaptureRequest.JPEG_ORIENTATION, rotation);
                    still.set(CaptureRequest.JPEG_QUALITY, (byte) (config.quality == 70 ? 70 : 95));
                    session.capture(still.build(), new CameraCaptureSession.CaptureCallback() {
                        @Override public void onCaptureFailed(CameraCaptureSession value, CaptureRequest request,
                                                              CaptureFailure failure) {
                            if (active() && shot == Shot.this && !failure.wasImageCaptured()) complete(null);
                        }
                    }, CAMERA);
                    // Do not attribute a late JPEG to another shutter press.
                    CAMERA.postDelayed(timeout, 10000);
                } catch (CameraAccessException | RuntimeException failed) {
                    complete(null);
                }
            }

            void complete(Uri uri) {
                CAMERA.removeCallbacks(timeout);
                shot = null;
                cancelFocus();
                if (uri == null) fail("Photo could not be saved");
                else post(() -> listener.saved(uri));
                if (pending != null) update(pending);
            }
        }

        void savePhoto(ImageReader reader) {
            if (!active() || reader != jpeg) return;
            Uri saved = null;
            try (Image image = reader.acquireLatestImage()) {
                if (image == null || shot == null || !shot.exposed) return;
                ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                if (!buffer.hasRemaining()) throw new IOException("Empty photo");
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                if (active()) saved = ImagingStore.save(activity, "DSC_", output -> output.write(bytes));
            } catch (IOException | RuntimeException failed) {
                // Report once, after releasing the ImageReader buffer.
            }
            if (shot != null) shot.complete(saved);
        }

        void startVideo(int display) {
            if (!active() || movie != null) return;
            if (session == null || !config.video || jpeg != null || !caps.video) {
                fail("Video unavailable");
                return;
            }
            CameraMovie next = new CameraMovie(activity);
            movie = next;
            try {
                recorder = next.prepare(caps.width, caps.height, controls.orientation(display), config.audio,
                        () -> CAMERA.post(() -> { if (movie == next) stopVideo(); }));
                configure();
            } catch (IOException | RuntimeException failed) {
                videoFailed();
            }
        }

        void videoFailed() {
            closeStream();
            discard();
            videoResult(null, "Recording unavailable");
        }

        void videoResult(Uri uri, String failure) {
            post(() -> {
                if (uri == null) listener.failed(failure);
                else listener.saved(uri);
                // Review and error screens can close the camera in the callback.
                if (current == this) CAMERA.post(this::configure);
            });
        }

        void stopVideo() {
            if (!active() || movie == null) return;
            if (!recording) { videoFailed(); return; }
            closeStream();
            if (!active()) { discard(); return; }
            recording = false;
            post(listener::stopped);
            try {
                Uri uri = movie.finish();
                videoResult(uri, "Video could not be saved");
            } catch (IOException | RuntimeException failed) {
                videoResult(null, "Video could not be saved");
            } finally {
                discard();
            }
        }

        void discard() {
            if (movie != null) movie.discard();
            movie = null;
            recorder = null; // CameraMovie owns this Surface.
            recording = false;
        }

        void closeStream() {
            ++stream;
            CAMERA.removeCallbacks(timeout);
            CAMERA.removeCallbacks(unlock);
            if (session != null) {
                try { session.stopRepeating(); } catch (CameraAccessException | RuntimeException ignored) {}
                try { session.close(); } catch (RuntimeException ignored) {}
                session = null;
            }
        }

        void release() {
            if (released) return;
            released = true;
            if (shot != null) CAMERA.removeCallbacks(shot.fallback);
            closeStream();
            discard();
            try { if (device != null) device.close(); } catch (RuntimeException ignored) {}
            try { if (jpeg != null) jpeg.close(); } catch (RuntimeException ignored) {}
            if (viewfinder != null) viewfinder.release();
        }
    }
}
