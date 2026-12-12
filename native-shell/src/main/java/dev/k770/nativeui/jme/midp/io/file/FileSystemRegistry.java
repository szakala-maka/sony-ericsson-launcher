package dev.k770.nativeui.jme.midp.io.file;
import java.util.*;
public final class FileSystemRegistry {
    public static Enumeration<String> listRoots(){return Collections.enumeration(Arrays.asList("c:/","e:/","javaapp:/"));}
}
