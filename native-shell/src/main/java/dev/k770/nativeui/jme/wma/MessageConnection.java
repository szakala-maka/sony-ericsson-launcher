package dev.k770.nativeui.jme.wma;
public interface MessageConnection extends dev.k770.nativeui.jme.midp.io.Connection { Message newMessage(String type); void send(Message message); }
