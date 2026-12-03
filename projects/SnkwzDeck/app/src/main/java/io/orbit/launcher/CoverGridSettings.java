package io.orbit.launcher;
final class CoverGridSettings {
 final MainActivity a;CoverGridSettings(MainActivity activity){a=activity;}
 void show(){String[] counts={"自动（横屏 5 列，竖屏自适应）","3","4","5","6","7"};int count=a.prefs.getInt("grid:columns",0);String[] gaps={"小 · 6dp","中 · 8dp","大 · 10dp"},effects={"边框","放大","无"};
  a.new DeckDialogBuilder(a).setTitle("游戏库 · 封面显示设置").setItems(new String[]{"封面比例：2:3（推荐 600×900 或更高清）","每行数量："+(count==0?counts[0]:count),"封面间距："+gaps[clamp(a.prefs.getInt("grid:gap",1),2)],"显示游戏名称："+(a.prefs.getBoolean("grid:names",true)?"开":"关"),"图片显示："+(a.prefs.getBoolean("grid:crop",false)?"填充裁切":"完整显示"),"焦点效果："+effects[clamp(a.prefs.getInt("grid:focus",0),2)]},(d,n)->{
   if(n==0)a.new DeckDialogBuilder(a).setTitle("封面比例 2:3").setMessage("所有封面采用固定 2:3 区域，支持 600×900、800×1200、1000×1500。默认等比缩放留边，不拉伸；可切换填充裁切。纯文字模式可在皮肤菜单关闭。").setPositiveButton("返回",(x,w)->show()).show();
   else if(n==1)choose("每行数量",counts,count==0?0:count-2,"grid:columns",true);
   else if(n==2)choose("封面间距",gaps,clamp(a.prefs.getInt("grid:gap",1),2),"grid:gap",false);
   else if(n==3){a.prefs.edit().putBoolean("grid:names",!a.prefs.getBoolean("grid:names",true)).apply();a.render();show();}
   else if(n==4){a.prefs.edit().putBoolean("grid:crop",!a.prefs.getBoolean("grid:crop",false)).apply();a.render();show();}
   else choose("焦点效果",effects,clamp(a.prefs.getInt("grid:focus",0),2),"grid:focus",false);
  }).setNegativeButton("返回",null).show();
 }
 void choose(String title,String[] values,int selected,String key,boolean columns){a.new DeckDialogBuilder(a).setTitle(title).setSingleChoiceItems(values,Math.max(0,Math.min(values.length-1,selected)),(d,n)->{a.prefs.edit().putInt(key,columns?(n==0?0:n+2):n).apply();d.dismiss();a.render();show();}).setNegativeButton("返回",(d,w)->show()).show();}
 static int clamp(int v,int max){return Math.max(0,Math.min(max,v));}
}
