package side.scratch.signal;

import lombok.Data;
import lombok.SneakyThrows;
import lombok.ToString;
import lombok.experimental.Accessors;

import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.HKDFParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.util.Arrays;
import java.util.Objects;

/**
 * In-order example of Signal's classical Double Ratchet, section 3.
 * The caller supplies a fresh shared secret and an authenticated initial responder public key.
 */
public final class DoubleRatchet {
    private static final int KEY_BYTES = 32;
    private static final byte MESSAGE_KEY = 0x01;
    private static final byte NEXT_CHAIN_KEY = 0x02;
    private static final byte[] ROOT_INFO = "DoubleRatchet sample".getBytes(StandardCharsets.US_ASCII);

    private KeyPair localDh;
    private PublicKey remoteDh;
    private byte[] rootKey;
    private byte[] sendingChain;
    private byte[] receivingChain;
    private int sent;
    private int received;
    private int previousSendingLength;

    private DoubleRatchet(byte[] sharedSecret, KeyPair localDh) {
        if (sharedSecret.length != KEY_BYTES) {
            throw new IllegalArgumentException("Expected a 32-byte initial shared secret");
        }
        this.rootKey = sharedSecret.clone();
        this.localDh = Objects.requireNonNull(localDh);
    }

    @SneakyThrows
    public static KeyPair generateRatchetKeyPair() {
        return KeyPairGenerator.getInstance("X25519").generateKeyPair();
    }

    public static DoubleRatchet initiator(byte[] sharedSecret, PublicKey responderPublicKey)
            throws GeneralSecurityException {
        var ratchet = new DoubleRatchet(sharedSecret, generateRatchetKeyPair());
        ratchet.remoteDh = responderPublicKey;
        byte[] derived = rootStep(ratchet.rootKey, ratchet.localDh, ratchet.remoteDh);
        ratchet.rootKey = rootKey(derived);
        ratchet.sendingChain = chainKey(derived);
        return ratchet;
    }

    public static DoubleRatchet responder(byte[] sharedSecret, KeyPair initialKeyPair) {
        return new DoubleRatchet(sharedSecret, initialKeyPair);
    }

    public synchronized Message encrypt(byte[] plaintext, byte[] associatedData) throws GeneralSecurityException {
        if (sendingChain == null || sent == Integer.MAX_VALUE) {
            throw new IllegalStateException("A sending chain is unavailable or exhausted");
        }
        var header = new Header().setRatchetKey(localDh.getPublic())
                .setPreviousChainLength(previousSendingLength).setMessageNumber(sent);
        byte[] ciphertext = crypt(Cipher.ENCRYPT_MODE, sendingChain, header, associatedData, plaintext);

        sendingChain = chainStep(sendingChain, NEXT_CHAIN_KEY);
        sent++;
        return new Message().setHeader(header).setCiphertext(ciphertext);
    }

    public synchronized byte[] decrypt(Message message, byte[] associatedData) throws GeneralSecurityException {
        Header header = message.getHeader();
        if (!Objects.equals(remoteDh, header.getRatchetKey())) {
            return receiveNewChain(message, associatedData);
        }
        if (receivingChain == null || received == Integer.MAX_VALUE || header.getMessageNumber() != received) {
            throw new GeneralSecurityException("Expected the next message in the receiving chain");
        }

        byte[] plaintext = crypt(Cipher.DECRYPT_MODE, receivingChain, header, associatedData, message.getCiphertext());
        receivingChain = chainStep(receivingChain, NEXT_CHAIN_KEY);
        received++;
        return plaintext;
    }

    private byte[] receiveNewChain(Message message, byte[] associatedData) throws GeneralSecurityException {
        Header header = message.getHeader();
        if (header.getMessageNumber() != 0 || header.getPreviousChainLength() != received) {
            throw new GeneralSecurityException("Expected all messages from the previous chain and message zero of the new chain");
        }

        // First DH step opens the incoming chain under our current private key.
        PublicKey nextRemote = header.getRatchetKey();
        byte[] incoming = rootStep(rootKey, localDh, nextRemote);
        byte[] nextReceiving = chainKey(incoming);
        byte[] plaintext = crypt(Cipher.DECRYPT_MODE, nextReceiving, header, associatedData, message.getCiphertext());

        // A fresh local key and a second DH step open the next outgoing chain.
        KeyPair nextLocal = generateRatchetKeyPair();
        byte[] outgoing = rootStep(rootKey(incoming), nextLocal, nextRemote);
        byte[] nextRoot = rootKey(outgoing);
        byte[] nextSending = chainKey(outgoing);
        byte[] advancedReceiving = chainStep(nextReceiving, NEXT_CHAIN_KEY);

        // Install the new state only after authentication and both derivations succeed.
        rootKey = nextRoot;
        sendingChain = nextSending;
        receivingChain = advancedReceiving;
        localDh = nextLocal;
        remoteDh = nextRemote;
        previousSendingLength = sent;
        sent = 0;
        received = 1;
        return plaintext;
    }

    private static byte[] rootStep(byte[] rootKey, KeyPair local, PublicKey remote) throws GeneralSecurityException {
        var dh = KeyAgreement.getInstance("X25519");
        dh.init(local.getPrivate());
        dh.doPhase(remote, true);
        return KDF.getInstance("HKDF-SHA256").deriveData(HKDFParameterSpec.ofExtract()
                .addSalt(rootKey).addIKM(dh.generateSecret()).thenExpand(ROOT_INFO, 2 * KEY_BYTES));
    }

    private static byte[] rootKey(byte[] derived) {
        return Arrays.copyOfRange(derived, 0, KEY_BYTES);
    }

    private static byte[] chainKey(byte[] derived) {
        return Arrays.copyOfRange(derived, KEY_BYTES, 2 * KEY_BYTES);
    }

    private static byte[] chainStep(byte[] chain, byte label) throws GeneralSecurityException {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(chain, "HmacSHA256"));
        return mac.doFinal(new byte[]{label});
    }

    private static byte[] crypt(int mode, byte[] chain, Header header, byte[] associatedData, byte[] input)
            throws GeneralSecurityException {
        byte[] messageKey = chainStep(chain, MESSAGE_KEY);
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        // Each message gets a fresh key, so the sample uses a fixed nonce.
        cipher.init(mode, new SecretKeySpec(messageKey, "AES"), new GCMParameterSpec(128, new byte[12]));
        byte[] dh = header.getRatchetKey().getEncoded();
        byte[] authenticatedHeader = ByteBuffer.allocate(4 * Integer.BYTES + associatedData.length + dh.length)
                .putInt(associatedData.length).put(associatedData)
                .putInt(dh.length).put(dh)
                .putInt(header.getPreviousChainLength()).putInt(header.getMessageNumber())
                .array();
        cipher.updateAAD(authenticatedHeader);
        return cipher.doFinal(input);
    }

    @Data
    @Accessors(chain = true)
    public static final class Header {
        private PublicKey ratchetKey;
        private int previousChainLength;
        private int messageNumber;
    }

    @Data
    @Accessors(chain = true)
    @ToString(onlyExplicitlyIncluded = true)
    public static final class Message {
        private Header header;
        private byte[] ciphertext;
    }
}
