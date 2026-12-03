package io.orbit.launcher;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;

/** Each dialog receives controller events in its own window, never the library behind it. */
final class DialogGamepad {
    static void attach(AlertDialog dialog){Window window=dialog.getWindow();if(window==null)return;Window.Callback delegate=window.getCallback();ViewGroup root=(ViewGroup)window.getDecorView();prepareFocus(root);
        GamepadMotion motion=new GamepadMotion(direction->{if(!dialog.isShowing())return;ensure(dialog);long now=SystemClock.uptimeMillis();delegate.dispatchKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,direction,0));delegate.dispatchKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_UP,direction,0));});
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View view){}public void onViewDetachedFromWindow(View view){motion.stop();}});
        window.setCallback((Window.Callback)Proxy.newProxyInstance(Window.Callback.class.getClassLoader(),new Class<?>[]{Window.Callback.class},(proxy,method,args)->{
            String name=method.getName();
            if(name.equals("dispatchGenericMotionEvent")&&motion.handle((MotionEvent)args[0]))return true;
            if(name.equals("dispatchKeyEvent")){KeyEvent e=(KeyEvent)args[0];if(e.getRepeatCount()==0&&KeyEvent.isGamepadButton(e.getKeyCode()))android.util.Log.d("SnkwzGamepad","dialog key="+e.getKeyCode()+" action="+e.getAction()+" device="+e.getDeviceId());int action=GamepadInput.action(e.getKeyCode());
                if(action==GamepadInput.LEFT_TAB||action==GamepadInput.RIGHT_TAB||action==GamepadInput.FAVORITE)return true;
                if(action==GamepadInput.CONFIRM&&e.getKeyCode()==KeyEvent.KEYCODE_BUTTON_A){ensure(dialog);if(e.getRepeatCount()>0)return true;View focused=root.findFocus();if(focused instanceof EditText){if(e.getAction()==KeyEvent.ACTION_DOWN){focused.performClick();((android.view.inputmethod.InputMethodManager)focused.getContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(focused,0);}return true;}if(focused!=null&&!(focused instanceof AbsListView)&&focused.isClickable()){if(e.getAction()==KeyEvent.ACTION_DOWN)focused.performClick();return true;}KeyEvent mapped=new KeyEvent(e.getDownTime(),e.getEventTime(),e.getAction(),KeyEvent.KEYCODE_DPAD_CENTER,0,e.getMetaState(),e.getDeviceId(),0,e.getFlags(),InputDevice.SOURCE_DPAD);return delegate.dispatchKeyEvent(mapped);}
                if(action==GamepadInput.BACK&&e.getKeyCode()==KeyEvent.KEYCODE_BUTTON_B){if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){Button cancel=dialog.getButton(DialogInterface.BUTTON_NEGATIVE);if(cancel!=null&&cancel.getVisibility()==View.VISIBLE&&cancel.isEnabled())cancel.performClick();else dialog.cancel();}motion.stop();return true;}
                if(action>=GamepadInput.UP&&action<=GamepadInput.RIGHT)ensure(dialog);
            }
            if(name.equals("onWindowFocusChanged")&&!((Boolean)args[0]))motion.stop();
            try{return method.invoke(delegate,args);}catch(InvocationTargetException exception){throw exception.getCause();}
        }));
        root.post(()->ensure(dialog));
    }
    static void prepareFocus(View view){if(view instanceof Button||view instanceof EditText||view instanceof AbsListView||view instanceof ScrollView||view instanceof HorizontalScrollView)view.setFocusableInTouchMode(true);if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)prepareFocus(((ViewGroup)view).getChildAt(i));}
    static void ensure(AlertDialog dialog){if(!dialog.isShowing())return;ViewGroup root=(ViewGroup)dialog.getWindow().getDecorView();ListView list=dialog.getListView();if(root.findFocus()!=null){if(list!=null&&root.findFocus()==list&&list.getSelectedItemPosition()<0)list.setSelection(Math.max(0,list.getCheckedItemPosition()));return;}if(list!=null&&list.getCount()>0){list.setFocusableInTouchMode(true);list.requestFocus();int checked=list.getCheckedItemPosition();list.setSelection(checked>=0?checked:0);return;}for(int which:new int[]{DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_POSITIVE,DialogInterface.BUTTON_NEUTRAL}){Button button=dialog.getButton(which);if(button!=null&&button.getVisibility()==View.VISIBLE){button.setFocusableInTouchMode(true);button.requestFocus();return;}}}
}
