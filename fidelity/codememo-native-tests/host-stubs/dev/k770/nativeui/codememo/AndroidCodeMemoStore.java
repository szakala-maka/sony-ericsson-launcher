package dev.k770.nativeui.codememo;
import java.io.IOException;
/** Any accidental host access to the Android store fails the test. Tests inject their own ephemeral vault. */
final class AndroidCodeMemoStore implements CodeMemoVault.Storage,CodeMemoVault.DeviceWrapper {
    AndroidCodeMemoStore(Object ignored){throw new AssertionError("Host test must inject an ephemeral synthetic vault");}
    public boolean exists(){throw new AssertionError();}
    public byte[] read()throws IOException {throw new AssertionError();}
    public void write(byte[] ciphertext)throws IOException {throw new AssertionError();}
    public byte[] wrap(byte[] plaintext){throw new AssertionError();}
    public byte[] unwrap(byte[] ciphertext){throw new AssertionError();}
}
