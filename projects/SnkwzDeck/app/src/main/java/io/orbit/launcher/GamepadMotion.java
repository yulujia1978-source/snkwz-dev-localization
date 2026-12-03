package io.orbit.launcher;
import android.os.*;
import android.view.*;
import java.util.function.IntConsumer;

/** Owns held-stick repeat for exactly one active window. */
final class GamepadMotion {
    final Handler handler=new Handler(Looper.getMainLooper());final GamepadInput.Repeat repeat=new GamepadInput.Repeat();final IntConsumer move;
    final Runnable tick=new Runnable(){public void run(){int direction=repeat.tick(SystemClock.uptimeMillis());if(direction!=0)move.accept(direction);if(repeat.held!=0)handler.postDelayed(this,40);}};
    GamepadMotion(IntConsumer move){this.move=move;}
    boolean handle(MotionEvent event){if(event.getAction()!=MotionEvent.ACTION_MOVE||!(event.isFromSource(InputDevice.SOURCE_JOYSTICK)||event.isFromSource(InputDevice.SOURCE_GAMEPAD)||event.isFromSource(InputDevice.SOURCE_DPAD)))return false;
        float flat=0;InputDevice device=event.getDevice();if(device!=null)for(int axis:new int[]{MotionEvent.AXIS_X,MotionEvent.AXIS_Y}){InputDevice.MotionRange range=device.getMotionRange(axis,event.getSource());if(range!=null)flat=Math.max(flat,range.getFlat());}
        int direction=GamepadInput.direction(event.getAxisValue(MotionEvent.AXIS_HAT_X),event.getAxisValue(MotionEvent.AXIS_HAT_Y),event.getAxisValue(MotionEvent.AXIS_X),event.getAxisValue(MotionEvent.AXIS_Y),flat);
        if(direction!=repeat.held)android.util.Log.d("SnkwzGamepad","axis direction="+direction+" device="+event.getDeviceId()+" source="+event.getSource());int step=repeat.update(direction,SystemClock.uptimeMillis());if(step!=0)move.accept(step);handler.removeCallbacks(tick);if(repeat.held!=0)handler.postDelayed(tick,40);return true;
    }
    void stop(){handler.removeCallbacks(tick);repeat.reset();}
}
