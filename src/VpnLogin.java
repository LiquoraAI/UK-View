package tv.local.ukview;
import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.*;
import android.security.keystore.*;
import android.util.Base64;
import android.view.accessibility.*;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

public final class VpnLogin extends AccessibilityService {
 private static final String ALIAS="ukview.vpn", RECORD="vpnEncrypted";
 private static final String ACT="com.cisco.anyconnect.vpn.android.ui.CredentialActivity";
 private static long until;
 private static boolean confirmed;
 private static String profile;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private long credentialUntil;
 static boolean saved(SharedPreferences p){return p.contains(RECORD);}
 static void clear(SharedPreferences p){stopLogin();p.edit().remove(RECORD).apply();}
 static void arm(SharedPreferences p,String name){
  stopLogin();
  if(saved(p)){profile=name;until=SystemClock.elapsedRealtime()+45000;}
 }
 static void stopLogin(){until=0;confirmed=false;profile=null;}
 private static SecretKey key(boolean create)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
  if(!create)throw new IllegalStateException();
  KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
  g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
   .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
  return g.generateKey();
 }
 static void save(SharedPreferences p,String name,String value)throws Exception{
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
  c.init(Cipher.ENCRYPT_MODE,key(true));c.updateAAD(name.getBytes("UTF-8"));
  String encrypted=Base64.encodeToString(c.getIV(),2)+"."+Base64.encodeToString(c.doFinal(value.getBytes("UTF-8")),2);
  p.edit().putString(RECORD,encrypted).putString("vpnProfile",name).apply();
 }
 private String read()throws Exception{
  SharedPreferences p=getSharedPreferences("local",0);
  if(!profile.equals(p.getString("vpnProfile","")))throw new IllegalStateException();
  String[] parts=p.getString(RECORD,"").split("[.]");
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
  c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(parts[0],2)));
  c.updateAAD(profile.getBytes("UTF-8"));
  return new String(c.doFinal(Base64.decode(parts[1],2)),"UTF-8");
 }
 public void onInterrupt(){stopLogin();}
 public void onAccessibilityEvent(AccessibilityEvent event){
  if(SystemClock.elapsedRealtime()>=until||!Home.CISCO.equals(event.getPackageName()))return;
  // Cisco 5.1 reports the credential activity and its input dialog as separate windows.
  if(ACT.equals(event.getClassName()))credentialUntil=SystemClock.elapsedRealtime()+4000;
  if(SystemClock.elapsedRealtime()<credentialUntil){
   handler.removeCallbacksAndMessages(null);handler.postDelayed(this::check,220);
  }
 }
 private void check(){
  if(SystemClock.elapsedRealtime()>=until)return;
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null||SystemClock.elapsedRealtime()>=credentialUntil||!Home.CISCO.equals(root.getPackageName()))return;
  try{
   List<AccessibilityNodeInfo> buttons=root.findAccessibilityNodeInfosByViewId("android:id/button1");
   if(buttons.size()!=1||!"连接".equals(buttons.get(0).getText().toString()))return;
   AccessibilityNodeInfo button=buttons.get(0);
   if(!button.isEnabled()||!button.isVisibleToUser())return;
   AccessibilityNodeInfo field=find(root);
   if(field==null||!field.isVisibleToUser())return;
   if(!confirmed && !field.isPassword() && !root.findAccessibilityNodeInfosByText("Please enter your username.").isEmpty()){
    if(android.text.TextUtils.isEmpty(field.getText()))return;
    confirmed=true;
    button.performAction(AccessibilityNodeInfo.ACTION_CLICK);
   }else if(confirmed&&field.isPassword()&&!root.findAccessibilityNodeInfosByText("Please enter your password.").isEmpty()){
    String secret=read();stopLogin();
    Bundle args=new Bundle();
    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,secret);
    if(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))button.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    args.clear();
   }
  }catch(Exception ignored){stopLogin();}finally{root.recycle();}
 }
 private AccessibilityNodeInfo find(AccessibilityNodeInfo node){
  if(node.isEditable()&&"android.widget.EditText".equals(node.getClassName()))return node;
  for(int i=0;i<node.getChildCount();i++){
   AccessibilityNodeInfo child=node.getChild(i);
   if(child!=null){AccessibilityNodeInfo result=find(child);if(result!=null)return result;}
  }
  return null;
 }
}
