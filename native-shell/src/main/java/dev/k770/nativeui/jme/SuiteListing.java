package dev.k770.nativeui.jme;

import java.io.IOException;
import java.io.InputStream;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads only resources of a fixed, bundled suite. No class loading or extraction. */
final class SuiteListing {
    final String name, id, iconPath;

    SuiteListing(String name, String id, String iconPath) {
        this.name = name;
        this.id = id;
        this.iconPath = iconPath;
    }

    interface IconReader { void read(InputStream png) throws IOException; }

    String read(InputStream asset, IconReader icon) throws IOException {
        // Prepared JARs have no guaranteed entry order. The icon can precede the manifest.
        String info = null;
        boolean foundIcon = false;
        try (ZipInputStream zip = new ZipInputStream(asset)) {
            for (ZipEntry file; (file = zip.getNextEntry()) != null; ) {
                if (iconPath.equals(file.getName())) {
                    icon.read(zip);
                    foundIcon = true;
                } else if ("META-INF/MANIFEST.MF".equals(file.getName())) {
                    Attributes attrs = new Manifest(zip).getMainAttributes();
                    info = name + "\nVersion " + attrs.getValue("MIDlet-Version")
                            + "\n" + attrs.getValue("MIDlet-Vendor")
                            + "\n" + attrs.getValue("MicroEdition-Profile")
                            + " / " + attrs.getValue("MicroEdition-Configuration");
                }
                if (foundIcon && info != null) break;
            }
        }
        if (info == null) throw new IOException("Missing suite manifest");
        return info;
    }
}
