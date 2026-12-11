package bd.edu.diu.stockpilot.infrastructure.ai;
import bd.edu.diu.stockpilot.repository.UserAISettingsRepository;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.nio.channels.FileChannel;
import java.security.*;
import java.util.*;

/** AES-GCM authenticates ciphertext and binds each secret to its owner using AAD. */
public final class CredentialEncryptionService {
    private final String externalKey;
    private final Path keyFile;
    private final UserAISettingsRepository repository;
    private byte[] loaded;
    public CredentialEncryptionService(String externalKey,Path keyFile,UserAISettingsRepository repository) { this.externalKey=externalKey; this.keyFile=keyFile.toAbsolutePath().normalize(); this.repository=repository; }
    private void protect(Path file,boolean directory) throws Exception {
        var acl=Files.getFileAttributeView(file,AclFileAttributeView.class,LinkOption.NOFOLLOW_LINKS);
        if (acl!=null) { acl.setAcl(List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(Files.getOwner(file,LinkOption.NOFOLLOW_LINKS)).setPermissions(EnumSet.allOf(AclEntryPermission.class)).build())); }
        else if (Files.getFileAttributeView(file,PosixFileAttributeView.class)!=null) { Files.setPosixFilePermissions(file,PosixFilePermissions.fromString(directory ? "rwx------" : "rw-------")); }
        else { throw new CredentialStorageException(); }
    }
    private synchronized byte[] master() {
        if (loaded!=null) { return loaded; }
        try {
            byte[] bytes;
            if (externalKey!=null && !externalKey.isBlank()) { bytes=Base64.getDecoder().decode(externalKey); }
            else {
                if (Files.isSymbolicLink(keyFile) || Files.isSymbolicLink(keyFile.getParent())) { throw new CredentialStorageException(); }
                if (!Files.exists(keyFile) && repository.encryptedCount()>0) { throw new CredentialStorageException(); }
                Files.createDirectories(keyFile.getParent()); protect(keyFile.getParent(),true);
                Path lockFile=keyFile.resolveSibling(keyFile.getFileName()+".lock");
                try (var channel=FileChannel.open(lockFile,StandardOpenOption.CREATE,StandardOpenOption.WRITE)) {
                    protect(lockFile,false);
                    try (var lock=channel.lock()) {
                        if (!Files.exists(keyFile)) {
                            if (repository.encryptedCount()>0) { throw new CredentialStorageException(); }
                            bytes=new byte[32]; new SecureRandom().nextBytes(bytes);
                            Files.createFile(keyFile); protect(keyFile,false); Files.write(keyFile,Base64.getEncoder().encode(bytes),StandardOpenOption.WRITE);
                        } else { protect(keyFile,false); if (Files.size(keyFile)>128) { throw new CredentialStorageException(); } bytes=Base64.getDecoder().decode(Files.readAllBytes(keyFile)); }
                    }
                }
            }
            if (bytes.length!=32) { throw new CredentialStorageException(); }
            repository.masterFingerprint(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))); loaded=bytes; return loaded;
        } catch (Exception ex) { throw new CredentialStorageException(); }
    }
    public String encrypt(String owner,String plaintext) {
        try {
            byte[] nonce=new byte[12];new SecureRandom().nextBytes(nonce);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(master(),"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(("stockpilot.user-ai:"+owner).getBytes(StandardCharsets.UTF_8));
            byte[] ciphertext=cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8)); return Base64.getEncoder().encodeToString(ByteBuffer.allocate(12+ciphertext.length).put(nonce).put(ciphertext).array());
        } catch (Exception ex) { throw new CredentialStorageException(); }
    }
    public String decrypt(String owner,String encrypted) {
        try {
            byte[] value=Base64.getDecoder().decode(encrypted); if (value.length<29) { throw new CredentialStorageException(); }
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(master(),"AES"),new GCMParameterSpec(128,Arrays.copyOfRange(value,0,12)));cipher.updateAAD(("stockpilot.user-ai:"+owner).getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(Arrays.copyOfRange(value,12,value.length)),StandardCharsets.UTF_8);
        } catch (Exception ex) { throw new CredentialStorageException(); }
    }
}
