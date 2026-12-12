package dev.k770.nativeui.jme.wma;
public interface MultipartMessage extends Message { void addMessagePart(MessagePart part); void setStartContentId(String id); void setSubject(String subject); }
