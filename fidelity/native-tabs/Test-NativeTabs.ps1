param([string]$JavaHome = '')
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$testBuild = Join-Path $projectRoot 'artifacts\android-launcher\native-tabs-host'
$stubs = Join-Path $testBuild 'stubs'
New-Item -ItemType Directory -Force -Path (Join-Path $stubs 'android\graphics') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $stubs 'dev\k770\nativeui') | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$graphics = Join-Path $stubs 'android\graphics'
# Tiny host API doubles. They record placement, never claim bitmap equivalence.
$sources = @{
    'Color.java' = @'
package android.graphics;
public class Color {
 public static int red(int c){return (c>>>16)&255;}
 public static int green(int c){return (c>>>8)&255;}
 public static int blue(int c){return c&255;}
 public static int rgb(int r,int g,int b){return 0xff000000|(r<<16)|(g<<8)|b;}
}
'@
    'Paint.java' = @'
package android.graphics;
public class Paint {
 public enum Align { LEFT }
 public float measureText(String value){return value.length()*10f;}
 public void setAntiAlias(boolean b){} public void setFilterBitmap(boolean b){}
 public void setDither(boolean b){} public void setTypeface(Object o){}
 public void setSubpixelText(boolean b){} public void setFontFeatureSettings(String s){}
 public void setAlpha(int a){} public void setTextAlign(Align a){} public void setTextSize(float s){} public void setColor(int c){}
}
'@
    'Bitmap.java' = @'
package android.graphics;
public class Bitmap {
 public final String name; private final int w,h;
 public Bitmap(String n,int w,int h){name=n;this.w=w;this.h=h;}
 public int getWidth(){return w;} public int getHeight(){return h;}
}
'@
    'Rect.java' = @'
package android.graphics;
public class Rect {public Rect(int a,int b,int c,int d){}}
'@
    'Canvas.java' = @'
package android.graphics;
public class Canvas {
 public final java.util.List<String> calls=new java.util.ArrayList<String>();
 public int save(){return 1;} public void restoreToCount(int n){}
 public void clipRect(int a,int b,int c,int d){} public void translate(float x,float y){}
 public void drawBitmap(Bitmap b,float x,float y,Paint p){calls.add(b.name+"@"+(int)x+","+(int)y);}
 public void drawBitmap(Bitmap b,Rect s,Rect d,Paint p){}
 public void drawText(String s,float x,float y,Paint p){}
 public void drawRect(float a,float b,float c,float d,Paint p){}
}
'@
}
foreach ($entry in $sources.GetEnumerator()) {
    [IO.File]::WriteAllText((Join-Path $graphics $entry.Key), $entry.Value)
}
$fixtures = @'
package dev.k770.nativeui;
import android.graphics.*;
class NativeArtwork {
 public Object regular=new Object();
 public NativeArtwork language=this;
 public String label(OriginalMenu.Label label){return "HOST TEST DOUBLE";}
 public OriginalMenu.OriginalResources resources=new OriginalMenu.OriginalResources(){
  public OriginalMenu.ResourceData findText(String s){return new OriginalMenu.ResourceData(new byte[]{1},"HOST TEST DOUBLE",s);}
  public OriginalMenu.ResourceData findIcon(String s,String i,String p){throw new UnsupportedOperationException();}
 };
 public Bitmap optional(String s){return null;}
 public int color(String s){return 0;}
 public Bitmap icon(String s){boolean inactive=s.contains("INACTIVE");return new Bitmap(s,inactive?44:65,inactive?29:35);}
 public Bitmap themeImage(String s){
  if(s.equals("Tab_selected_image"))return new Bitmap(s,69,39);
  if(s.equals("Tab_unselected_image"))return new Bitmap(s,48,33);
  return new Bitmap(s,240,71);
 }
}
class NativeChrome {
 public static final int SOFTKEY_TOP=290;
 public void drawTabTitle(Canvas c,String s){} public void drawSoftkeys(Canvas c,String a,String b,String d){}
 public String text(String s){return s;}
}
'@
$fixturePath=Join-Path $stubs 'dev\k770\nativeui\NativeTabFixtures.java'
[IO.File]::WriteAllText($fixturePath,$fixtures)
$production=Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui'
$files=@((Join-Path $production 'OriginalMenu.java'),(Join-Path $production 'NativeNavigation.java'),
    (Join-Path $production 'MenuMotion.java'),(Join-Path $production 'NativeTabs.java'),(Join-Path $PSScriptRoot 'NativeTabsTest.java'),(Join-Path $PSScriptRoot 'MenuMotionTest.java'),$fixturePath)
$files+=@(Get-ChildItem -LiteralPath $graphics -Filter '*.java' | ForEach-Object {$_.FullName})
& $javac -encoding UTF-8 --release 8 -d $testBuild @files
if ($LASTEXITCODE -ne 0) {throw 'NativeTabs host compilation failed'}
& $java -cp $testBuild dev.k770.nativeui.NativeTabsTest (Join-Path $projectRoot 'android-launcher\native-shell\src\main\assets\sony\fs\tpa\preset\system\menu\menu.ml')
if ($LASTEXITCODE -ne 0) {throw 'NativeTabs host tests failed'}
& $java -cp $testBuild dev.k770.nativeui.MenuMotionTest
if ($LASTEXITCODE -ne 0) {throw 'Menu motion host tests failed'}
$androidJar=Join-Path $env:ANDROID_HOME 'platforms\android-35\android.jar'
& $javac -encoding UTF-8 --release 8 -Xlint:all -cp $androidJar -sourcepath (Join-Path $production '..\..\..') -d (Join-Path $testBuild 'api35') (Join-Path $production 'NativeTabs.java')
if ($LASTEXITCODE -ne 0) {throw 'NativeTabs API35 compilation failed'}
Write-Output 'PASS NativeTabs: Java8/API35 production compilation'
