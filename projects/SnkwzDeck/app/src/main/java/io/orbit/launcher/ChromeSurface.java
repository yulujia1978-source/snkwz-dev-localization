package io.orbit.launcher;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** Plain palette-aware cards; no bundled scene or platform imagery. */
public final class ChromeSurface extends Drawable {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final float density;private final int panel,focus;private boolean active,pressed;
 public ChromeSurface(float density,int panel,int focus){this.density=density;this.panel=panel;this.focus=focus;}
 @Override public boolean isStateful(){return true;}
 @Override protected boolean onStateChange(int[] states){boolean a=false,p=false;for(int state:states){a|=state==android.R.attr.state_selected||state==android.R.attr.state_focused;p|=state==android.R.attr.state_pressed;}if(active==a&&pressed==p)return false;active=a;pressed=p;invalidateSelf();return true;}
 @Override public void draw(Canvas canvas){RectF box=new RectF(getBounds());box.inset(3*density,3*density);paint.setStyle(Paint.Style.FILL);paint.setColor(panel);canvas.drawRoundRect(box,12*density,12*density,paint);if(active||pressed){paint.setColor((focus&0xffffff)|0x20000000);canvas.drawRoundRect(box,12*density,12*density,paint);}paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth((active?3:1)*density);paint.setColor(active?focus:((focus&0xffffff)|0x40000000));canvas.drawRoundRect(box,12*density,12*density,paint);}
 @Override public void setAlpha(int alpha){}@Override public void setColorFilter(ColorFilter filter){}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
