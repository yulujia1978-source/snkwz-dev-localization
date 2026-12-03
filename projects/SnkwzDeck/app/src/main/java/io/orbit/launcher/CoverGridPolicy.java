package io.orbit.launcher;
/** Renderer-independent grid contract, shared with any future desktop renderer. */
final class CoverGridPolicy {
 static final int[] GAPS={6,8,10};
 static int columns(int widthDp,boolean landscape,int requested,boolean covers){
  if(!covers)return 1;
  if(requested>=3&&requested<=7)return requested;
  return landscape?5:Math.max(2,Math.min(7,(widthDp+8)/128));
 }
 static String titleFallback(String preferred,String english){return !PegasusMedia.chineseTitle(preferred)&&english!=null&&!english.isEmpty()?english:preferred;}
 static int gap(int index){return GAPS[Math.max(0,Math.min(2,index))];}
 static int coverHeight(int width){return Math.max(1,Math.round(width*1.5f));}
 static int next(int position,int count,int columns,int direction){
  if(count==0)return -1;position=Math.max(0,Math.min(count-1,position));columns=Math.max(1,columns);
  if(direction==19)return position<columns?-1:position-columns;
  if(direction==20)return position/columns==(count-1)/columns?position:Math.min(count-1,position+columns);
  if(direction==21)return position%columns==0?position:position-1;
  if(direction==22)return position%columns==columns-1||position+1>=count?position:position+1;
  return position;
 }
 static int sample(int width,int height,int targetWidth,int targetHeight){
  int sample=1;while(sample<16384&&width/(sample*2)>=targetWidth&&height/(sample*2)>=targetHeight)sample*=2;return sample;
 }
 static int bucket(int dimension){return Math.max(128,Math.min(1024,((dimension+127)/128)*128));}
}
