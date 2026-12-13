package com.codelink.app;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Small native line icons, shared by navigation and connection cards. */
final class UiGlyph extends Drawable {
 private final String name;private final Paint paint=new Paint(3);private final int color;
 UiGlyph(String name,int color){this.name=name;this.color=color;}
 public void draw(Canvas canvas){canvas.save();canvas.translate(getBounds().left,getBounds().top);canvas.scale(getBounds().width()/24f,getBounds().height()/24f);paint.setColor(color);paint.setStrokeWidth(1.6f);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
  switch(name){
   case"terminal":rect(canvas,3,4,21,20,3);path(canvas,7,9,10,12,7,15);line(canvas,13,15,17,15);break;
   case"devices":case"phone":rect(canvas,6,2,18,22,3);line(canvas,10,18,14,18);break;
   case"monitor":rect(canvas,2,3,22,17,2);line(canvas,12,17,12,21);line(canvas,8,21,16,21);break;
   case"workspace":for(int y:new int[]{3,14})for(int x:new int[]{3,14})rect(canvas,x,y,x+7,y+7,1.4f);break;
   case"settings":canvas.drawCircle(12,12,4,paint);for(int i=0;i<8;i++){double a=i*Math.PI/4;line(canvas,12+(float)Math.cos(a)*8,12+(float)Math.sin(a)*8,12+(float)Math.cos(a)*10,12+(float)Math.sin(a)*10);}canvas.drawCircle(12,12,8,paint);break;
   case"messages":path(canvas,5,17,5,9,7,5,12,3,17,5,19,9,19,17,5,17);line(canvas,10,21,14,21);break;
   case"link":path(canvas,9,15,5,19,2,16,3,12,8,7,12,7);path(canvas,15,9,19,5,22,8,21,12,16,17,12,17);line(canvas,8,16,16,8);break;
   case"scan":path(canvas,8,3,3,3,3,8);path(canvas,16,3,21,3,21,8);path(canvas,3,16,3,21,8,21);path(canvas,16,21,21,21,21,16);line(canvas,3,12,21,12);break;
   case"shield":path(canvas,12,2,20,5,19,15,12,22,5,15,4,5,12,2);path(canvas,8,11,11,14,16,9);break;
   case"check":path(canvas,5,12,10,17,20,6);break;
   case"back":path(canvas,14,5,7,12,14,19);break;
   case"more":for(int x:new int[]{5,12,19})canvas.drawCircle(x,12,.8f,paint);break;
   case"expand":path(canvas,8,3,3,3,3,8);path(canvas,16,3,21,3,21,8);path(canvas,3,16,3,21,8,21);path(canvas,16,21,21,21,21,16);break;
   case"refresh":path(canvas,20,5,20,11,14,11);path(canvas,4,19,4,13,10,13);canvas.drawArc(4,4,20,20,205,150,false,paint);canvas.drawArc(4,4,20,20,25,150,false,paint);break;
   case"send":path(canvas,22,2,15,22,11,13,2,9,22,2);line(canvas,11,13,17,7);break;
   default:line(canvas,5,12,19,12);path(canvas,14,7,19,12,14,17);break;
  }canvas.restore();}
 private void rect(Canvas c,float l,float t,float r,float b,float radius){c.drawRoundRect(l,t,r,b,radius,radius,paint);}
 private void line(Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,paint);}
 private void path(Canvas c,float... points){Path p=new Path();p.moveTo(points[0],points[1]);for(int i=2;i<points.length;i+=2)p.lineTo(points[i],points[i+1]);c.drawPath(p,paint);}
 public void setAlpha(int alpha){paint.setAlpha(alpha);}public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
