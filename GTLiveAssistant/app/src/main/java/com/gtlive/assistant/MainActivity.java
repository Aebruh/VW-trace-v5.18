package com.gtlive.assistant;
import android.app.*;import android.os.*;import android.content.*;import android.net.Uri;import android.provider.Settings;import android.media.projection.MediaProjectionManager;import android.widget.*;
public class MainActivity extends Activity {
 EditText[] crops=new EditText[4]; CheckBox autoLayout,explain,recordEvidence;
 @Override public void onCreate(Bundle state){super.onCreate(state); LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(28,28,28,28);ScrollView page=new ScrollView(this);page.addView(l);setContentView(page);TextView title=new TextView(this);title.setText("GT Live Assistant • Internal validation candidate\nNot validated for autonomous play. Offline structural tablebase and estimated risk evaluation; no LLM. Optional floating Auto toggle with all-action evaluation, route search and execution diagnostics for recognized surgery panels. Enable Accessibility and share the entire screen.");title.setTextSize(19);l.addView(title);
 autoLayout=new CheckBox(this);autoLayout.setText("Automatically locate surgery dialog");autoLayout.setChecked(true);l.addView(autoLayout);explain=new CheckBox(this);explain.setText("Show reasoning explanation");l.addView(explain);
 String[] names={"Left %","Top %","Right %","Bottom %"};String[] defaults={"10","7","90","95"}; for(int i=0;i<4;i++){TextView t=new TextView(this);t.setText(names[i]);l.addView(t);crops[i]=new EditText(this);crops[i].setInputType(2);crops[i].setText(defaults[i]);l.addView(crops[i]);}TextView tip=new TextView(this);tip.setText("Automatic mode locates the blue dialog. Tap the floating recommendation or the Set crop notification action to open a screenshot preview and drag the crop handles. Saved crops are separate for portrait and landscape. Test on the browser simulator first.");l.addView(tip);
 Button browser=new Button(this);browser.setText("Simulator portrait crop");l.addView(browser);browser.setOnClickListener(v->{autoLayout.setChecked(false);String[] c={"8","25","92","83"};for(int j=0;j<4;j++)crops[j].setText(c[j]);});
 Button practice=new Button(this);practice.setText("Enable Auto accessibility permission");l.addView(practice);practice.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Optional automatic tool taps").setMessage("GT Auto tools uses Android Accessibility to identify the active window and send taps only while you turn on the floating Auto button. Enable it only for games or simulators where automation is permitted. You can disable it anytime in Settings.").setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show());
 recordEvidence=new CheckBox(this);recordEvidence.setText("Record surgery diagnostics locally (optional)");l.addView(recordEvidence);
 Button export=new Button(this);export.setText("Export diagnostic ZIP");l.addView(export);export.setOnClickListener(v->exportEvidence());
 Button clear=new Button(this);clear.setText("Clear diagnostic logs");l.addView(clear);clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Delete local observations?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{stopService(new Intent(this,CaptureService.class));new java.io.File(getFilesDir(),"surgery-observations.csv").delete();new java.io.File(getFilesDir(),"surgery-flight.csv").delete();}).show());
 Button lab=new Button(this);lab.setText("Open Native Training Lab");l.addView(lab);lab.setOnClickListener(v->new TrainingLab(this).show());
 Button db=new Button(this);db.setText("Game knowledge: tools and diagnosis plans");l.addView(db);db.setOnClickListener(v->showKnowledge());
 Button start=new Button(this);start.setText("Start live screen recognition");l.addView(start);start.setOnClickListener(v->{if(!Settings.canDrawOverlays(this)){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));return;}try{int[] c=readCrop();if(c[0]>=c[2]||c[1]>=c[3])throw new Exception();startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),42);}catch(Exception e){Toast.makeText(this,"Enter a valid crop between 0 and 100",Toast.LENGTH_SHORT).show();}});
 Button stop=new Button(this);stop.setText("Stop capture");l.addView(stop);stop.setOnClickListener(v->stopService(new Intent(this,CaptureService.class)));}
 void exportEvidence(){
  if(!new java.io.File(getFilesDir(),"surgery-flight.csv").exists()&&!new java.io.File(getFilesDir(),"surgery-observations.csv").exists()){Toast.makeText(this,"No diagnostics recorded",Toast.LENGTH_SHORT).show();return;}
  Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"GT-surgery-diagnostics-"+System.currentTimeMillis()+".zip");startActivityForResult(save,43);
 }
 void saveEvidence(Uri uri){
  new Thread(()->{try(java.io.OutputStream stream=getContentResolver().openOutputStream(uri);java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(stream)){
   for(String name:new String[]{"surgery-flight.csv","surgery-observations.csv"}){
    java.io.File f=new java.io.File(getFilesDir(),name);if(!f.exists())continue;
    zip.putNextEntry(new java.util.zip.ZipEntry(name));try(java.io.InputStream in=new java.io.FileInputStream(f)){in.transferTo(zip);}zip.closeEntry();
   }
   zip.putNextEntry(new java.util.zip.ZipEntry("README.txt"));zip.write(("Local opt-in diagnostic data. Stop capture before export. This candidate uses offline structural tables, adapted V33 weights, and validated observation guards. The V36 offline recovery search is not directly integrated. Gesture completion does not establish tool success. Observations are OCR-derived and may be missing or incorrect. No raw screen images or chat are exported. Manual actions are not directly recorded.\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));zip.closeEntry();
  runOnUiThread(()->Toast.makeText(this,"Diagnostic ZIP saved",Toast.LENGTH_SHORT).show());
  }catch(Exception e){runOnUiThread(()->Toast.makeText(this,"Unable to export diagnostics",Toast.LENGTH_LONG).show());}}).start();
 }
 void showKnowledge(){
 StringBuilder b=new StringBuilder("GROWTOPIA GAME ONLY\nNominal plans omit random complications. Follow observed game state; exact server probabilities are unknown.\n\nTOOLS\n");
 for(GameKnowledge.Tool t:GameKnowledge.TOOLS)b.append(t.name()).append("\nRequires: ").append(t.requires()).append("\nEffect: ").append(t.effect()).append("\nWaste: ").append(t.waste()).append("\nFailure: ").append(t.failure()).append("\n\n");
 b.append("MODIFIERS\n");for(GameKnowledge.Modifier mod:GameKnowledge.MODIFIERS)b.append(mod.name()).append(": ").append(mod.effect()).append("\n");
 b.append("\nDIAGNOSIS PLANS\n");
 for(GameKnowledge.Case c:GameKnowledge.CASES)b.append(c.name()).append("\nClues: ").append(c.clues()).append("\nNominal: ").append(GameKnowledge.route(c,false)).append("\nSpecial: ").append(c.special()).append("\n\n");
 TextView content=new TextView(this);content.setText(b.toString());content.setPadding(24,12,24,12);content.setTextIsSelectable(true);
 ScrollView scroll=new ScrollView(this);scroll.addView(content);new AlertDialog.Builder(this).setTitle("Game knowledge").setView(scroll).setPositiveButton("Close",null).show();
 }
 int[] readCrop(){int[] c=new int[4];for(int i=0;i<4;i++){c[i]=Integer.parseInt(crops[i].getText().toString());if(c[i]<0||c[i]>100)throw new IllegalArgumentException();}return c;}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==43&&result==RESULT_OK&&data!=null&&data.getData()!=null){saveEvidence(data.getData());return;}if(req==42&&result==RESULT_OK&&data!=null){Intent i=new Intent(this,CaptureService.class).putExtra("code",result).putExtra("consent",data).putExtra("crop",readCrop()).putExtra("autoLayout",autoLayout.isChecked()).putExtra("explain",explain.isChecked()).putExtra("recordEvidence",recordEvidence.isChecked());startForegroundService(i);moveTaskToBack(true);}}
}