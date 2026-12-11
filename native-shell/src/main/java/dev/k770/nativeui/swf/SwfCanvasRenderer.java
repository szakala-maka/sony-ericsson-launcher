package dev.k770.nativeui.swf;

import android.graphics.*;
import java.util.*;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Native Canvas adapter for decoded original graphics. Never claims to execute the movie's scripts. */
public final class SwfCanvasRenderer {
    public static final class Result {
        public final List<String> limitations;
        public final int shapesDrawn,bitmapsDrawn;
        private Result(State state){limitations=frozen(new ArrayList<String>(state.issues));
            shapesDrawn=state.shapes;bitmapsDrawn=state.bitmaps;}
        /** Structural rendering status only; pixel fidelity still requires an original-screen comparison. */
        public boolean hasLimitations(){return !limitations.isEmpty();}
    }
    private static final class State {
        final LinkedHashSet<String> issues=new LinkedHashSet<String>();
        int shapes,bitmaps,remaining=10000;
    }
    private final Map<BitmapSymbol,Bitmap> bitmaps=new WeakHashMap<BitmapSymbol,Bitmap>();
    private static final class Cx {
        final double[] mul,add;
        Cx(){mul=new double[]{1,1,1,1};add=new double[]{0,0,0,0};}
        Cx(Cx parent,ColorTransform child){
            int[] m={child.rm,child.gm,child.bm,child.am},a={child.ra,child.ga,child.ba,child.aa};
            mul=new double[4];add=new double[4];
            for(int i=0;i<4;i++){mul[i]=parent.mul[i]*m[i]/256;add[i]=parent.add[i]+parent.mul[i]*a[i];}
        }
        int color(int color){
            int[] c={(color>>>16)&255,(color>>>8)&255,color&255,color>>>24};
            for(int i=0;i<4;i++)c[i]=Math.max(0,Math.min(255,(int)Math.round(c[i]*mul[i]+add[i])));
            return c[3]<<24|c[0]<<16|c[1]<<8|c[2];
        }
        ColorFilter filter(){
            return new ColorMatrixColorFilter(new float[]{
                (float)mul[0],0,0,0,(float)add[0],0,(float)mul[1],0,0,(float)add[1],
                0,0,(float)mul[2],0,(float)add[2],0,0,0,(float)mul[3],(float)add[3]});
        }
    }
    /** Stretch to the explicitly supplied rectangle; caller chooses the intended aspect ratio. */
    public synchronized Result drawFrame(Canvas canvas,SwfMovie movie,int frame,RectF target){
        if(movie.bounds.xMax==movie.bounds.xMin||movie.bounds.yMax==movie.bounds.yMin)
            throw new IllegalArgumentException("Empty movie bounds");
        State state=new State();for(Issue issue:movie.issues)state.issues.add(issue.toString());
        int save=canvas.save();
        try{
            canvas.clipRect(target);canvas.translate(target.left,target.top);
            canvas.scale(target.width()/(movie.bounds.xMax-movie.bounds.xMin),target.height()/(movie.bounds.yMax-movie.bounds.yMin));
            canvas.translate(-movie.bounds.xMin,-movie.bounds.yMin);
            SwfTimeline.Snapshot snapshot=SwfTimeline.sample(movie.root,frame);
            if((snapshot.background>>>24)!=0){Paint bg=new Paint();bg.setColor(snapshot.background);
                canvas.drawRect(movie.bounds.xMin,movie.bounds.yMin,movie.bounds.xMax,movie.bounds.yMax,bg);}
            timeline(canvas,movie,movie.root,frame,new Cx(),state,new HashSet<Integer>());
        }finally{canvas.restoreToCount(save);}
        return new Result(state);
    }
    /** Draw one original symbol at its original local twip coordinates; no invented centering or artwork. */
    public synchronized Result drawSymbol(Canvas canvas,SwfMovie movie,int symbolId,int frame){
        State state=new State();symbol(canvas,movie,symbolId,frame,new Cx(),state,new HashSet<Integer>());
        return new Result(state);
    }
    /** Clear decoded Android bitmap cache when the owning View is released. */
    public synchronized void clearCache(){bitmaps.clear();}
    private static android.graphics.Matrix matrix(SwfMovie.Matrix m){
        android.graphics.Matrix out=new android.graphics.Matrix();
        out.setValues(new float[]{(float)m.a,(float)m.c,(float)m.tx,(float)m.b,(float)m.d,(float)m.ty,0,0,1});return out;
    }
    private Bitmap bitmap(BitmapSymbol symbol){
        Bitmap bitmap=bitmaps.get(symbol);if(bitmap==null){
            bitmap=Bitmap.createBitmap(symbol.pixels(),symbol.width,symbol.height,Bitmap.Config.ARGB_8888);
            bitmaps.put(symbol,bitmap);
        }return bitmap;
    }
    private void timeline(Canvas canvas,SwfMovie movie,Timeline timeline,int frame,Cx cx,State state,Set<Integer> visiting){
        SwfTimeline.Snapshot snapshot=SwfTimeline.sample(timeline,frame);
        state.issues.addAll(snapshot.limitations);
        // A mask cannot be approximated as a visible shape or silently ignored.
        int maskedUntil=0;
        for(SwfTimeline.Instance instance:snapshot.displayList.values()){
            if(instance.clipDepth>instance.depth){state.issues.add("Mask at depth "+instance.depth+" unsupported; masked interval omitted");
                maskedUntil=Math.max(maskedUntil,instance.clipDepth);continue;}
            if(instance.depth<=maskedUntil)continue;
            int save=canvas.save();try{
                canvas.concat(matrix(instance.matrix));
                symbol(canvas,movie,instance.characterId,frame-instance.placedAt,new Cx(cx,instance.color),state,visiting);
            }finally{canvas.restoreToCount(save);}
        }
    }
    private void symbol(Canvas canvas,SwfMovie movie,int id,int frame,Cx cx,State state,Set<Integer> visiting){
        if(frame<0)throw new IllegalArgumentException("Negative symbol frame");
        if(--state.remaining<0){state.issues.add("Rendering instance budget exceeded");return;}
        Symbol symbol=movie.symbols.get(id);
        if(symbol==null){state.issues.add("Missing original character "+id);return;}
        if(symbol instanceof Shape){shape(canvas,movie,(Shape)symbol,cx,state);state.shapes++;}
        else if(symbol instanceof BitmapSymbol){
            // Bitmap symbols occupy one pixel per 20 twips when directly placed.
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);paint.setColorFilter(cx.filter());
            int save=canvas.save();try{canvas.scale(20,20);canvas.drawBitmap(bitmap((BitmapSymbol)symbol),0,0,paint);}finally{canvas.restoreToCount(save);}
            state.bitmaps++;
        }else if(symbol instanceof Sprite){
            if(visiting.size()>=32||!visiting.add(id)){state.issues.add("Recursive/cyclic sprite "+id+" omitted");return;}
            try{
                Timeline timeline=((Sprite)symbol).timeline;
                if(timeline.frames.isEmpty()){state.issues.add("Empty sprite "+id);return;}
                state.issues.add("Sprite "+id+" sampled declaratively; script stop/goto/duplicate are not applied");
                timeline(canvas,movie,timeline,frame%timeline.frames.size(),cx,state,visiting);
            }finally{visiting.remove(id);}
        }else state.issues.add("Character "+id+": "+((UnsupportedSymbol)symbol).reason);
    }
    private static Path path(List<SwfPaths.Contour> contours){
        Path path=new Path();path.setFillType(Path.FillType.EVEN_ODD);
        for(SwfPaths.Contour contour:contours){if(contour.edges.isEmpty())continue;
            Edge first=contour.edges.get(0);path.moveTo(first.x0,first.y0);
            for(Edge e:contour.edges){if(e.curved)path.quadTo(e.cx,e.cy,e.x1,e.y1);else path.lineTo(e.x1,e.y1);}
            if(contour.closed)path.close();
        }return path;
    }
    private void shape(Canvas canvas,SwfMovie movie,Shape shape,Cx cx,State state){
        for(int i=1;i<=shape.fills.size();i++){
            List<SwfPaths.Contour> contours=SwfPaths.fill(shape,i);boolean closed=true;
            if(contours.isEmpty())continue;
            for(SwfPaths.Contour contour:contours)if(!contour.closed)closed=false;
            if(!closed){state.issues.add("Open fill contour in character "+shape.id+" fill "+i+" omitted");continue;}
            Path path=path(contours);Fill fill=shape.fills.get(i-1);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            if(fill.type==0){paint.setColor(cx.color(fill.color));canvas.drawPath(path,paint);}
            else if(fill.type==16||fill.type==18){
                if(fill.interpolationMode!=0||fill.spreadMode>2){state.issues.add("Unsupported gradient interpolation/spread in "+shape.id);continue;}
                int n=fill.stops.size();int[] colors=new int[n];float[] positions=new float[n];boolean sorted=true;
                for(int j=0;j<n;j++){colors[j]=cx.color(fill.stops.get(j).color);positions[j]=fill.stops.get(j).ratio/255f;
                    if(j>0&&positions[j]<positions[j-1])sorted=false;}
                if(!sorted){state.issues.add("Unsorted gradient stops in "+shape.id);continue;}
                if(n==1){paint.setColor(colors[0]);canvas.drawPath(path,paint);continue;}
                Shader.TileMode mode=fill.spreadMode==1?Shader.TileMode.MIRROR:fill.spreadMode==2?Shader.TileMode.REPEAT:Shader.TileMode.CLAMP;
                Shader shader=fill.type==16?new LinearGradient(-16384,0,16384,0,colors,positions,mode):
                    new RadialGradient(0,0,16384,colors,positions,mode);
                shader.setLocalMatrix(matrix(fill.matrix));paint.setShader(shader);canvas.drawPath(path,paint);
            }else if(fill.type>=64&&fill.type<=67){
                Symbol original=movie.symbols.get(fill.bitmapId);
                if(!(original instanceof BitmapSymbol)){state.issues.add("Missing/unsupported bitmap fill "+fill.bitmapId+" in "+shape.id);continue;}
                BitmapSymbol originalBitmap=(BitmapSymbol)original;Bitmap bitmap=bitmap(originalBitmap);
                paint.setFilterBitmap(fill.type<66);paint.setColorFilter(cx.filter());
                if((fill.type&1)!=0){
                    int save=canvas.save();try{canvas.clipPath(path);canvas.concat(matrix(fill.matrix));canvas.drawBitmap(bitmap,0,0,paint);}
                    finally{canvas.restoreToCount(save);}
                }else{
                    Shader shader=new BitmapShader(bitmap,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
                    shader.setLocalMatrix(matrix(fill.matrix));paint.setShader(shader);canvas.drawPath(path,paint);
                }
                state.bitmaps++;
            }else state.issues.add("Unsupported fill 0x"+Integer.toHexString(fill.type)+" in "+shape.id);
        }
        for(int i=1;i<=shape.lines.size();i++){
            Line line=shape.lines.get(i-1);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(line.width);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(cx.color(line.color));
            canvas.drawPath(path(SwfPaths.line(shape,i)),paint);
        }
    }
}
