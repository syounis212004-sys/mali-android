import java.nio.file.*;
import java.security.*;
import java.util.*;
public class SignTemplatePack {
 public static void main(String[] args) throws Exception {
  if(args.length!=3) throw new IllegalArgumentException("keystore payload output");
  char[] store=Objects.requireNonNull(System.getenv("KS_PASS")).toCharArray();
  char[] pass=Objects.requireNonNull(System.getenv("KEY_PASS")).toCharArray();
  try {
   KeyStore ks=KeyStore.getInstance(Path.of(args[0]).toFile(),store);
   String alias=Objects.requireNonNull(System.getenv("KEY_ALIAS"));
   PrivateKey key=(PrivateKey)ks.getKey(alias,pass);
   if(key==null)throw new IllegalArgumentException("Missing key");
   String alg=switch(key.getAlgorithm()){case "RSA"->"SHA256withRSA";case "EC"->"SHA256withECDSA";default->throw new IllegalArgumentException("Unsupported key");};
   byte[] payload=Files.readAllBytes(Path.of(args[1]));
   if(payload.length<1||payload.length>160000)throw new IllegalArgumentException("Invalid payload size");
   byte[] domain="MALI-TEMPLATES-V1\u0000".getBytes(java.nio.charset.StandardCharsets.UTF_8);
   Signature signer=Signature.getInstance(alg);signer.initSign(key);signer.update(domain);signer.update(payload);
   byte[] sig=signer.sign();
   Signature verifier=Signature.getInstance(alg);verifier.initVerify(ks.getCertificate(alias));verifier.update(domain);verifier.update(payload);
   if(!verifier.verify(sig))throw new SecurityException("Signature self-check failed");
   var b64=Base64.getEncoder();
   String json="{\"schema\":1,\"payload\":\""+b64.encodeToString(payload)+"\",\"signature\":\""+b64.encodeToString(sig)+"\"}";
   if(json.length()>256*1024)throw new IllegalArgumentException("Pack too large");
   Files.writeString(Path.of(args[2]),json);
  } finally {Arrays.fill(store,'\0');Arrays.fill(pass,'\0');}
 }
}
