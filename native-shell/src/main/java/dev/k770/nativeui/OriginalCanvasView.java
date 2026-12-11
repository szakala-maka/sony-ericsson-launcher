package dev.k770.nativeui;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.io.*;
import java.util.*;

/** Native Canvas renderer of original resource bytes in original 240x320 coordinates. */
public final class OriginalCanvasView extends View {
    public static final int WIDTH=240, HEIGHT=320;
    private final Paint nearest=new Paint();
    private Bitmap frame=Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
    private final List<Layer> scene=new ArrayList<>();
    private int clearColor=Color.TRANSPARENT;

    public interface Layer { void draw(Canvas nativeCanvas); }

    public static final class ImageLayer implements Layer {
        private final Bitmap original;
        private final float x,y;
        private final Paint pixels=new Paint();
        public final String provenance;
        public ImageLayer(byte[] originalEncoded,String provenance,float x,float y)throws IOException {
            if(provenance==null||provenance.trim().isEmpty())throw new IOException("Original resource provenance required");
            if(OriginalPng.signature(originalEncoded)){
                OriginalPng decoded=OriginalPng.decode(originalEncoded);
                original=Bitmap.createBitmap(decoded.copyArgb(),decoded.width,decoded.height,Bitmap.Config.ARGB_8888);
            }else{
                BitmapFactory.Options options=new BitmapFactory.Options();options.inScaled=false;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
                original=BitmapFactory.decodeByteArray(originalEncoded,0,originalEncoded.length,options);
            }
            if(original==null)throw new IOException("Original image format not decoded; no fallback artwork");
            original.setDensity(Bitmap.DENSITY_NONE);pixels.setFilterBitmap(false);pixels.setAntiAlias(false);pixels.setDither(false);
            this.provenance=provenance;this.x=x;this.y=y;
        }
        @Override public void draw(Canvas canvas){canvas.drawBitmap(original,x,y,pixels);}
        public int width(){return original.getWidth();}
        public int height(){return original.getHeight();}
    }

    /** Baseline/size must come from recovered layout/render metrics, never an Android sp guess. */
    public static final class TextLayer implements Layer {
        private final String decodedOriginalText;
        private final float x,baseline;
        private final Paint font=new Paint();
        public final String provenance;
        public TextLayer(String decodedOriginalText,Typeface originalFont,String provenance,
                         float sizeInNativePixels,int color,float x,float baseline,Paint.Align alignment,
                         boolean recoveredAntiAlias,boolean recoveredSubpixel){
            if(decodedOriginalText==null||originalFont==null||provenance==null||provenance.isEmpty())
                throw new IllegalArgumentException("Original text, font and layout provenance required");
            if(!(sizeInNativePixels>0)||Float.isInfinite(sizeInNativePixels))throw new IllegalArgumentException("Original font metrics required");
            this.decodedOriginalText=decodedOriginalText;this.provenance=provenance;this.x=x;this.baseline=baseline;
            font.setTypeface(originalFont);font.setTextSize(sizeInNativePixels);font.setColor(color);font.setTextAlign(alignment);
            font.setAntiAlias(recoveredAntiAlias);font.setSubpixelText(recoveredSubpixel);font.setDither(false);
        }
        @Override public void draw(Canvas canvas){canvas.drawText(decodedOriginalText,x,baseline,font);}
    }

    public OriginalCanvasView(Context context){super(context);nearest.setFilterBitmap(false);nearest.setAntiAlias(false);nearest.setDither(false);setFocusable(true);}
    public void setScene(int originalBackground,List<Layer> originalLayers){
        clearColor=originalBackground;scene.clear();scene.addAll(originalLayers);compose();invalidate();
    }
    private void compose(){Canvas canvas=new Canvas(frame);canvas.drawColor(clearColor,PorterDuff.Mode.SRC);for(Layer layer:scene)layer.draw(canvas);}
    public Bitmap copyNativeFrame(){return frame.copy(Bitmap.Config.ARGB_8888,false);}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.drawColor(Color.BLACK);
        float scale=Math.min(getWidth()/(float)WIDTH,getHeight()/(float)HEIGHT);
        if(scale<=0)return;
        float left=(getWidth()-WIDTH*scale)/2,top=(getHeight()-HEIGHT*scale)/2;
        canvas.drawBitmap(frame,null,new RectF(left,top,left+WIDTH*scale,top+HEIGHT*scale),nearest);
    }
}
