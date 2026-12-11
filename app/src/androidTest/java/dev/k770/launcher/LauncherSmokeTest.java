package dev.k770.launcher;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Dependency-free device regression runner; installs only on a test emulator. */
public final class LauncherSmokeTest extends Instrumentation {
    private int checks;
    private final StringBuilder log=new StringBuilder();
    @Override public void onCreate(Bundle args) {super.onCreate(args); start();}
    private void check(boolean condition,String name) {checks++; if(!condition)throw new AssertionError(name);log.append("PASS ").append(name).append('\n');}
    private Activity launch(Class<?> type,String tool) {
        Intent i=new Intent(getTargetContext(),type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
        if(tool!=null)i.putExtra("tool",tool);
        Activity a=startActivitySync(i);waitForIdleSync();return a;
    }
    private void key(int code){sendKeyDownUpSync(code);waitForIdleSync();}
    private String visible(Activity a) {
        StringBuilder text=new StringBuilder();runOnMainSync(()->collect(a.getWindow().getDecorView(),text));return text.toString();
    }
    private void collect(View v,StringBuilder b){if(v instanceof TextView)b.append(((TextView)v).getText()).append('\n');if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),b);}}
    private void finishActivity(Activity a){runOnMainSync(a::finish);waitForIdleSync();}
    private void capture(String name) throws Exception {
        getUiAutomation().waitForIdle(500,5000);
        android.os.SystemClock.sleep(500);
        Bitmap frame=getUiAutomation().takeScreenshot();
        if(frame==null)throw new AssertionError("Screenshot unavailable: "+name);
        File directory=new File(getTargetContext().getExternalFilesDir(null),"verification");
        if(!directory.isDirectory()&&!directory.mkdirs())throw new AssertionError("Cannot create screenshot directory");
        try(FileOutputStream output=new FileOutputStream(new File(directory,name+".png"))){frame.compress(Bitmap.CompressFormat.PNG,100,output);}
        frame.recycle();
    }
    private AlertDialog dialog(Activity a) throws Exception {java.lang.reflect.Field field=LauncherActivity.class.getDeclaredField("activeDialog");field.setAccessible(true);return (AlertDialog)field.get(a);}
    private List<EditText> editors(AlertDialog d){List<EditText> result=new ArrayList<>();runOnMainSync(()->findEditors(d.getWindow().getDecorView(),result));return result;}
    private void findEditors(View v,List<EditText> result){if(v instanceof EditText)result.add((EditText)v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)findEditors(g.getChildAt(i),result);}}
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            List<ResolveInfo> homes=getTargetContext().getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0);
            boolean home=false;for(ResolveInfo info:homes)if(info.activityInfo.packageName.equals(getTargetContext().getPackageName()))home=true;
            check(home,"registered as Android HOME handler");
            Activity a=launch(LauncherActivity.class,null);
            check(visible(a).contains("K770"),"standby renders");
            capture("standby");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(visible(a).contains("Entertainment")&&visible(a).contains("File manager"),"centre opens twelve-icon menu");
            capture("main-menu");
            key(KeyEvent.KEYCODE_DPAD_UP);key(KeyEvent.KEYCODE_DPAD_LEFT);key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(visible(a).contains("Appearance"),"wrapped D-pad navigation reaches Settings");
            key(KeyEvent.KEYCODE_BACK);
            key(KeyEvent.KEYCODE_4);
            check(visible(a).contains("Inbox & conversations"),"numeric menu shortcut reaches Messaging");
            key(KeyEvent.KEYCODE_BACK);key(KeyEvent.KEYCODE_SOFT_LEFT);
            check(visible(a).contains("K770"),"left softkey returns standby from menu");
            key(KeyEvent.KEYCODE_DPAD_RIGHT);
            check(visible(a).contains("Find app")||visible(a).contains("Applications"),"standby right opens Applications");
            capture("applications");
            key(KeyEvent.KEYCODE_BACK);key(KeyEvent.KEYCODE_DPAD_DOWN);
            check(visible(a).contains("Contact list"),"standby down opens Contacts");
            finishActivity(a);

            // A remapped OEM Menu key must take precedence over its default left-softkey action.
            getTargetContext().getSharedPreferences("launcher",0).edit().putInt("keyRight",KeyEvent.KEYCODE_MENU).commit();
            a=launch(LauncherActivity.class,null);key(KeyEvent.KEYCODE_MENU);
            check(visible(a).contains("Contact list"),"remapped Menu key performs the right-softkey action");
            getTargetContext().getSharedPreferences("launcher",0).edit().remove("keyRight").commit();finishActivity(a);

            a=launch(LauncherActivity.class,null);key(KeyEvent.KEYCODE_DPAD_RIGHT);key(KeyEvent.KEYCODE_MENU);
            AlertDialog stale=dialog(a);check(stale!=null&&stale.isShowing(),"hardware Menu opens app options");
            getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(getTargetContext(),LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            check(!stale.isShowing(),"HOME dismisses stale app-options dialog");
            check(visible(a).contains("K770"),"HOME resets shell to standby");finishActivity(a);

            a=launch(LauncherActivity.class,null);key(KeyEvent.KEYCODE_DPAD_CENTER);key(KeyEvent.KEYCODE_4);key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_DPAD_CENTER);
            AlertDialog composeDialog=dialog(a);check(composeDialog!=null,"message editor opens with physical keys");
            List<EditText> draft=editors(composeDialog);check(draft.size()==2,"message has recipient and body fields");
            runOnMainSync(()->{draft.get(0).setText("12345");draft.get(1).setText("Unsent rotation test");});
            ActivityMonitor recreate=addMonitor(LauncherActivity.class.getName(),null,false);Activity original=a;runOnMainSync(original::recreate);
            a=waitForMonitorWithTimeout(recreate,15000);removeMonitor(recreate);check(a!=null,"activity recreates while editing message");waitForIdleSync();
            List<EditText> restored=editors(dialog(a));check(restored.size()==2&&"12345".contentEquals(restored.get(0).getText())&&"Unsent rotation test".contentEquals(restored.get(1).getText()),"unsent message survives activity recreation");
            finishActivity(a);

            final Intent[] captured={null};
            ActivityMonitor monitor=new ActivityMonitor(){@Override public ActivityResult onStartActivity(Intent intent){captured[0]=new Intent(intent);return new ActivityResult(Activity.RESULT_CANCELED,null);}};
            a=launch(LauncherActivity.class,null);final Activity host=a;
            addMonitor(monitor);runOnMainSync(()->PhoneBridge.dial(host,"+44123#"));removeMonitor(monitor);
            check(captured[0]!=null&&Intent.ACTION_DIAL.equals(captured[0].getAction()),"dial uses user-confirmed Android dialler");
            check("+44123#".equals(captured[0].getData().getSchemeSpecificPart()),"dial preserves number including hash");
            captured[0]=null;addMonitor(monitor);runOnMainSync(()->PhoneBridge.compose(host,"12345","Test body"));removeMonitor(monitor);
            check(captured[0]!=null&&Intent.ACTION_SENDTO.equals(captured[0].getAction()),"SMS redirects to compose");
            check("Test body".equals(captured[0].getStringExtra("sms_body")),"SMS body preserved");
            List<AppCatalog.Entry> apps=AppCatalog.load(getTargetContext());
            check(!apps.isEmpty(),"app catalog discovers launchable Android apps");
            boolean own=false;for(AppCatalog.Entry entry:apps)if(entry.packageName.equals(getTargetContext().getPackageName()))own=true;
            check(!own,"app catalog excludes recursive launcher entry");
            captured[0]=null;addMonitor(monitor);AppCatalog.Entry entry=apps.get(0);runOnMainSync(()->entry.launch(host));removeMonitor(monitor);
            check(captured[0]!=null&&captured[0].getComponent()!=null&&entry.className.equals(captured[0].getComponent().getClassName()),"app drawer launches selected Android component");
            finishActivity(a);

            String[] expressions={"2+3*4","(2+3)*4","2^3^2","-2^2","sqrt(81)+2^3","sin(30)","cos(60)","log(100)","ln(e)","ans+1","1e3/4","10%3","abs(-3)","2*pi"};
            double[] expected={14,20,512,-4,17,.5,.5,2,1,8,250,1,3,2*Math.PI};
            for(int i=0;i<expressions.length;i++)check(Math.abs(new CalculatorEngine(expressions[i],7).parse()-expected[i])<1e-8,"calculator: "+expressions[i]);
            for(String bad:new String[]{"1/0","sqrt(-1)","2**3","sin 2","tan(90)","2pi","","1e309"}){
                boolean rejected=false;try{new CalculatorEngine(bad,0).parse();}catch(IllegalArgumentException ex){rejected=true;}check(rejected,"calculator rejects invalid expression: "+bad);
            }
            for(String tool:new String[]{"notes","calculator","stopwatch","converter","help"}){
                a=launch(ToolsActivity.class,tool);check(!visible(a).trim().isEmpty(),tool+" screen renders");finishActivity(a);
            }
            a=launch(FilesActivity.class,null);check(visible(a).contains("Choose folder"),"file manager opens without broad storage permission");finishActivity(a);
            result.putString("stream","PASS "+checks+" device checks\n"+log);finish(Activity.RESULT_OK,result);
        } catch(Throwable ex) {result.putString("stream","FAIL after "+checks+" checks\n"+log+android.util.Log.getStackTraceString(ex));finish(Activity.RESULT_CANCELED,result);}
    }
}
