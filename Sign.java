import com.android.apksig.*;
import java.io.*;import java.util.*;import java.security.*;import java.security.cert.X509Certificate;
class Sign{
 public static void main(String[] a)throws Exception{
 char[] pass=System.getenv("KEY_PASS").toCharArray(); KeyStore ks=KeyStore.getInstance("PKCS12");
 try(InputStream in=new FileInputStream(new File(System.getenv("SIGNING_DIR"),"signing.p12"))){ks.load(in,pass);}
 ApkSigner.SignerConfig s=new ApkSigner.SignerConfig.Builder("ukview",(PrivateKey)ks.getKey("ukview",pass),Collections.singletonList((X509Certificate)ks.getCertificate("ukview"))).build();
 File file=new File("UKView.apk");
 new ApkSigner.Builder(Collections.singletonList(s)).setInputApk(new File("out/main.apk")).setOutputApk(file).setV1SigningEnabled(false).setV2SigningEnabled(true).setMinSdkVersion(28).build().sign();
 if(!new ApkVerifier.Builder(file).build().verify().isVerified())throw new IOException("signature");
 }}
