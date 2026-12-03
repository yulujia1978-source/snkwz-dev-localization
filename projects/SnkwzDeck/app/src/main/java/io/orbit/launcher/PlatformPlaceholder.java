package io.orbit.launcher;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** Lightweight vector fallback: no bundled artwork, no I/O. Platform label identifies the system. */
final class PlatformPlaceholder extends Drawable {
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF body=new RectF();final String platform;final int panel,muted;
 PlatformPlaceholder(String platform,int panel,int muted){this.platform=platform;this.panel=panel;this.muted=muted;}
 public void draw(Canvas c){Rect b=getBounds();float w=b.width(),h=b.height(),cx=b.exactCenterX(),cy=b.top+h*.44f;
  p.setColor(panel);p.setStyle(Paint.Style.FILL);c.drawRect(b,p);p.setColor(muted);p.setStrokeWidth(Math.max(2,w*.015f));p.setStyle(Paint.Style.STROKE);
  body.set(cx-w*.28f,cy-w*.15f,cx+w*.28f,cy+w*.15f);c.drawRoundRect(body,w*.07f,w*.07f,p);
  c.drawLine(cx-w*.19f,cy,cx-w*.07f,cy,p);c.drawLine(cx-w*.13f,cy-w*.06f,cx-w*.13f,cy+w*.06f,p);
  p.setStyle(Paint.Style.FILL);c.drawCircle(cx+w*.13f,cy-w*.04f,w*.025f,p);c.drawCircle(cx+w*.20f,cy+w*.025f,w*.025f,p);
  p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));p.setTextSize(w*.15f);String text=platform;while(p.measureText(text)>w*.85f&&p.getTextSize()>8)p.setTextSize(p.getTextSize()-1);c.drawText(text,cx,cy+w*.38f,p);
 }
 public void setAlpha(int alpha){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.OPAQUE;}
}
