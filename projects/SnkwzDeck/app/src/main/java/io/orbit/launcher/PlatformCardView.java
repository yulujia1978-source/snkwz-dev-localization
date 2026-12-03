package io.orbit.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Full scene artwork with a product silhouette and an embossed platform title. */
public class PlatformCardView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final String title;
    private final Bitmap background,product;
    private final boolean fullArtwork;
    public PlatformCardView(Context context,String title,Bitmap background,Bitmap product,boolean fullArtwork){super(context);this.title=title;this.background=background;this.product=product;this.fullArtwork=fullArtwork;setFocusable(true);setClickable(true);setContentDescription(title+" 平台");}
    @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        canvas.save();if(isPressed()){canvas.scale(.97f,.97f,w/2,h/2);}Path outer=new Path();outer.addRoundRect(new RectF(0,0,w,h),w*.065f,w*.065f,Path.Direction.CW);canvas.clipPath(outer);paint.setShader(null);paint.setAlpha(255);paint.setStyle(Paint.Style.FILL);
        canvas.drawBitmap(background,null,new RectF(0,0,w,h),paint);
        if(!fullArtwork){
            if(product!=null){float availableW=w*.88f,availableH=h*.65f;float scale=Math.min(availableW/product.getWidth(),availableH/product.getHeight());float pw=product.getWidth()*scale,ph=product.getHeight()*scale;float top=h*.1f+(availableH-ph)/2;
                canvas.save();canvas.clipRect(w*.04f,0,w*.96f,h*.89f);canvas.translate(0,(top+ph)*2);canvas.scale(1,-1);paint.setAlpha(25);canvas.drawBitmap(product,null,new RectF((w-pw)/2,top,(w+pw)/2,top+ph),paint);canvas.restore();paint.setAlpha(255);canvas.drawBitmap(product,null,new RectF((w-pw)/2,top,(w+pw)/2,top+ph),paint);
            }
            paint.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD_ITALIC));float size=h*.20f;paint.setTextSize(size);float maxWidth=w*.77f;if(paint.measureText(title)>maxWidth){size*=maxWidth/paint.measureText(title);paint.setTextSize(size);}float left=(w-paint.measureText(title))/2,baseline=h*.87f;
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.rgb(4,15,30));for(int i=4;i>0;i--)canvas.drawText(title,left+i,baseline+i,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(h*.012f);paint.setColor(Color.rgb(5,125,220));canvas.drawText(title,left,baseline+1,paint);
            paint.setStyle(Paint.Style.FILL);paint.setShader(new LinearGradient(0,baseline-size,0,baseline,new int[]{Color.WHITE,Color.rgb(195,222,243),Color.rgb(85,118,148),Color.WHITE,Color.rgb(81,190,246)},new float[]{0,.38f,.52f,.68f,1},Shader.TileMode.CLAMP));canvas.drawText(title,left,baseline,paint);paint.setShader(null);
        }
        if(isSelected()||isFocused()){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(2,w*.012f));paint.setColor(isFocused()?Color.WHITE:Color.rgb(107,232,255));canvas.drawRoundRect(new RectF(w*.013f,h*.015f,w*.987f,h*.985f),w*.075f,w*.075f,paint);}
        canvas.restore();paint.setStyle(Paint.Style.FILL);
    }
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
}
