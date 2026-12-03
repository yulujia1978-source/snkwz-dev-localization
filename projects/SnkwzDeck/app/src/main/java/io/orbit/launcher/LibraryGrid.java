package io.orbit.launcher;
import android.content.res.Configuration;
import android.os.Parcelable;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
/** Recycled, vertically scrolling native grid. Only visible cells ask for thumbnails. */
final class LibraryGrid extends GridView {
 final MainActivity a;final ArrayList<MainActivity.Game> data=new ArrayList<>();final Cards adapter=new Cards();
 boolean covers,names,crop;int columns=5,effect;int cursor;
 LibraryGrid(MainActivity activity){super(activity);a=activity;setTag("library:grid");setFocusable(true);setFocusableInTouchMode(true);setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);setClipToPadding(false);setClipChildren(false);setPadding(a.dp(4),a.dp(4),a.dp(4),a.dp(4));setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));setDrawSelectorOnTop(false);setStretchMode(STRETCH_COLUMN_WIDTH);setVerticalScrollBarEnabled(true);setAdapter(adapter);setRecyclerListener(view->{if(view instanceof Cell){Cell cell=(Cell)view;a.coverLoader.clear(cell.image);cell.bound=null;}});
  setOnItemClickListener((p,v,index,id)->{cursor=index;updateFocus();a.openGame(data.get(index));});
  setOnItemLongClickListener((p,v,index,id)->{cursor=index;manage();return true;});
  setOnItemSelectedListener(new OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int index,long id){cursor=index;updateFocus();}public void onNothingSelected(AdapterView<?> p){updateFocus();}});
  setOnFocusChangeListener((v,focused)->{if(focused&&data.size()>0&&getSelectedItemPosition()<0)setSelection(Math.min(cursor,data.size()-1));updateFocus();});
 }
 static final class Viewport {final Parcelable state;final int cursor;Viewport(Parcelable state,int cursor){this.state=state;this.cursor=cursor;}}
 Viewport viewport(){return new Viewport(super.onSaveInstanceState(),cursor);}
 void restoreViewport(Viewport state){if(state!=null&&!data.isEmpty()){cursor=Math.max(0,Math.min(state.cursor,data.size()-1));super.onRestoreInstanceState(state.state);}}
 void submit(List<MainActivity.Game> list){covers=!a.prefs.getBoolean("skin:textOnly",false)&&!a.skin.list;names=a.prefs.getBoolean("grid:names",true);crop=a.prefs.getBoolean("grid:crop",false);effect=CoverGridSettings.clamp(a.prefs.getInt("grid:focus",0),2);
  columns=CoverGridPolicy.columns(a.getResources().getConfiguration().screenWidthDp,a.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE,a.prefs.getInt("grid:columns",0),covers);
  setNumColumns(columns);int gap=a.dp(CoverGridPolicy.gap(a.prefs.getInt("grid:gap",1)));setHorizontalSpacing(gap);setVerticalSpacing(gap);data.clear();data.addAll(list);cursor=Math.min(cursor,Math.max(0,data.size()-1));adapter.notifyDataSetChanged();setSelection(0);cursor=0;
 }
 String tagAt(int position){MainActivity.Game g=data.get(position);return "game:"+g.uri+g.name;}
 Object focusIdentity(){return data.isEmpty()?"library:grid":tagAt(cursor);}
 boolean restore(Object identity){if(identity instanceof String&&((String)identity).startsWith("game:")){for(int i=0;i<data.size();i++)if(identity.equals(tagAt(i))){cursor=i;requestFocus();if(getSelectedItemPosition()!=i)setSelection(i);updateFocus();return true;}}return false;}
 boolean move(int direction){if(data.isEmpty())return false;int target=CoverGridPolicy.next(cursor,data.size(),columns,direction);if(target<0)return false;requestFocusFromTouch();cursor=target;setSelection(target);updateFocus();return true;}
 void confirm(){if(!data.isEmpty())a.openGame(data.get(Math.min(cursor,data.size()-1)));}
 void manage(){if(!data.isEmpty())a.manageGame(data.get(Math.min(cursor,data.size()-1)));}
 void favorite(){if(data.isEmpty())return;MainActivity.Game game=data.get(Math.min(cursor,data.size()-1));String key="fav:"+game.uri+game.name;a.prefs.edit().putBoolean(key,!a.prefs.getBoolean(key,false)).apply();a.populate();}
 void updateFocus(){for(int i=0;i<getChildCount();i++){View child=getChildAt(i);if(child instanceof Cell)((Cell)child).highlight(hasFocus()&&getFirstVisiblePosition()+i==cursor);}}
 @Override protected void layoutChildren(){super.layoutChildren();updateFocus();}
 final class Cards extends BaseAdapter {
  public int getCount(){return data.size();}public MainActivity.Game getItem(int i){return data.get(i);}public long getItemId(int i){return i;}
  public View getView(int position,View recycled,ViewGroup parent){Cell cell=recycled instanceof Cell?(Cell)recycled:new Cell();cell.bind(data.get(position));cell.highlight(hasFocus()&&position==cursor);return cell;}
 }
 final class Cell extends LinearLayout {
  final FrameLayout art;final ImageView image;final TextView title;final Paint border=new Paint(Paint.ANTI_ALIAS_FLAG);String bound;boolean active;
  Cell(){super(a);setOrientation(VERTICAL);setPadding(0,0,0,0);setFocusable(false);setClickable(false);setWillNotDraw(false);art=new FrameLayout(a);image=new ImageView(a);image.setFocusable(false);art.addView(image,new FrameLayout.LayoutParams(-1,-1));addView(art,new LinearLayout.LayoutParams(-1,1));title=a.label("",13,a.TEXT);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);title.setGravity(Gravity.CENTER_VERTICAL);title.setPadding(a.dp(3),0,a.dp(3),0);addView(title,new LinearLayout.LayoutParams(-1,a.dp(28*a.skin.scale)));setLayoutParams(new AbsListView.LayoutParams(-1,-2));}
  void bind(MainActivity.Game g){String identity=tagAtGame(g);String titleText=a.gameTitle(g);setContentDescription(titleText+" · "+a.librarySystem(g)+(a.prefs.getBoolean("fav:"+g.uri+g.name,false)?" · 已收藏":""));title.setText(titleText);title.setVisibility(!covers||names?VISIBLE:GONE);art.setVisibility(covers?VISIBLE:GONE);image.setScaleType(crop?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
   String key=identity+"|"+g.coverUri+"|"+g.coverStamp+"|"+covers+"|"+a.coverLoader.generation;
   if(!key.equals(bound)){bound=key;a.coverLoader.clear(image);image.setImageDrawable(new PlatformPlaceholder(a.platformLabel(a.librarySystem(g)),a.PANEL,a.MUTED));if(covers&&g.coverUri!=null&&!g.coverUri.isEmpty()){int width=Math.max(128,(getWidth()>0?getWidth():Math.max(128,getResources().getDisplayMetrics().widthPixels/columns))-a.dp(6));a.coverLoader.load(image,g.coverUri,g.coverStamp,width,CoverGridPolicy.coverHeight(width),()->{},error->{});}}
   setBackgroundColor(a.PANEL);
  }
  String tagAtGame(MainActivity.Game g){return "game:"+g.uri+g.name;}
  void highlight(boolean selected){active=selected;setSelected(selected);float scale=selected&&effect==1?1+Math.min(.025f,a.dp(CoverGridPolicy.gap(a.prefs.getInt("grid:gap",1)))*.65f/Math.max(1,Math.max(getWidth(),getHeight()))):1;setScaleX(scale);setScaleY(scale);invalidate();}
  @Override protected void onMeasure(int w,int h){int width=MeasureSpec.getSize(w);int inner=Math.max(1,width-getPaddingLeft()-getPaddingRight());int artHeight=CoverGridPolicy.coverHeight(inner);art.getLayoutParams().height=artHeight;
   int height=covers?artHeight+getPaddingTop()+getPaddingBottom()+(names?a.dp(28*a.skin.scale):0):a.dp(64*Math.max(1,a.skin.scale));if(!covers)title.getLayoutParams().height=height-getPaddingTop()-getPaddingBottom();else title.getLayoutParams().height=a.dp(28*a.skin.scale);super.onMeasure(w,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));}
  @Override public void draw(Canvas canvas){super.draw(canvas);if(active&&effect==0){border.setColor(a.skin.focus);border.setStyle(Paint.Style.STROKE);border.setStrokeWidth(a.dp(3));float inset=a.dp(1.5f);canvas.drawRect(inset,inset,getWidth()-inset,getHeight()-inset,border);}}
 }
}
