package io.orbit.launcher;
import java.util.Objects;
public class CoverGridPolicyTest {
 static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
 public static void main(String[] args){
  for(int w:new int[]{640,720,960,1280})eq(5,CoverGridPolicy.columns(w,true,0,true));
  eq(2,CoverGridPolicy.columns(320,false,0,true));eq(3,CoverGridPolicy.columns(412,false,0,true));eq(6,CoverGridPolicy.columns(800,false,0,true));
  for(int c=3;c<=7;c++){eq(c,CoverGridPolicy.columns(360,false,c,true));eq(c,CoverGridPolicy.columns(1280,true,c,true));}
  eq(1,CoverGridPolicy.columns(1280,true,7,false));eq(5,CoverGridPolicy.columns(640,true,999,true));
  eq("征服世界",CoverGridPolicy.titleFallback("征服世界","The Loop Master"));eq("The Loop Master",CoverGridPolicy.titleFallback("1944","The Loop Master"));eq("1944",CoverGridPolicy.titleFallback("1944",null));
  eq(900,CoverGridPolicy.coverHeight(600));eq(1200,CoverGridPolicy.coverHeight(800));eq(1500,CoverGridPolicy.coverHeight(1000));
  eq(6,CoverGridPolicy.gap(0));eq(8,CoverGridPolicy.gap(1));eq(10,CoverGridPolicy.gap(2));eq(6,CoverGridPolicy.gap(-1));eq(10,CoverGridPolicy.gap(99));
  eq(-1,CoverGridPolicy.next(3,12,5,19));eq(2,CoverGridPolicy.next(7,12,5,19));eq(10,CoverGridPolicy.next(5,12,5,20));eq(11,CoverGridPolicy.next(9,12,5,20));eq(11,CoverGridPolicy.next(11,12,5,20));
  eq(5,CoverGridPolicy.next(5,12,5,21));eq(4,CoverGridPolicy.next(4,12,5,22));eq(8,CoverGridPolicy.next(7,12,5,22));eq(-1,CoverGridPolicy.next(0,0,5,20));
  for(int c=3;c<=7;c++){int p=0;while(true){int n=CoverGridPolicy.next(p,10001,c,20);if(n==p)break;p=n;}eq(10000/c,p/c);while(p>=c)p=CoverGridPolicy.next(p,10001,c,19);if(p<0||p>=c)throw new AssertionError("return to first row failed");}
  eq(1,CoverGridPolicy.sample(600,900,384,576));eq(2,CoverGridPolicy.sample(1000,1500,384,576));eq(4,CoverGridPolicy.sample(2000,3000,384,576));
  eq(128,CoverGridPolicy.bucket(20));eq(384,CoverGridPolicy.bucket(300));eq(1024,CoverGridPolicy.bucket(5000));
  System.out.println("PASS cover grid: 2:3 dimensions, adaptive/default/manual columns, gaps, no row wrap, incomplete last row, 10001-item navigation, sharp thumbnail buckets");
 }
}
