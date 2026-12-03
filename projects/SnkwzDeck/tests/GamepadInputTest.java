package io.orbit.launcher;
import java.util.*;
public class GamepadInputTest {
 static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  eq(GamepadInput.CONFIRM,GamepadInput.action(96));eq(GamepadInput.BACK,GamepadInput.action(97));eq(GamepadInput.LEFT_TAB,GamepadInput.action(102));eq(GamepadInput.RIGHT_TAB,GamepadInput.action(103));eq(GamepadInput.FAVORITE,GamepadInput.action(99));for(int k=19;k<=22;k++)eq(k,GamepadInput.action(k));eq(0,GamepadInput.action(29));
  eq(0,GamepadInput.direction(0,0,.1f,-.2f,0));eq(22,GamepadInput.direction(0,0,.9f,0,.05f));eq(19,GamepadInput.direction(0,0,0,-.9f,.05f));eq(21,GamepadInput.direction(-1,0,1,0,0));eq(0,GamepadInput.direction(0,0,.5f,0,.5f));
  GamepadInput.Repeat r=new GamepadInput.Repeat();eq(22,r.update(22,0));eq(0,r.update(22,100));eq(0,r.tick(349));eq(22,r.tick(350));eq(0,r.tick(400));eq(22,r.tick(470));eq(19,r.update(19,480));eq(0,r.update(0,490));eq(0,r.tick(1000));r.update(21,1010);r.reset();eq(0,r.tick(2000));
  System.out.println("Gamepad policy passed: d-pad/A/B/L/R/X, keyboard passthrough, stick deadzone, hat priority, immediate direction changes, held repeat, neutral and focus-loss reset.");
 }
}
