package dev.k770.nativeui;

/** Observed 7x7 page, exact UTF-16 at original MAIN 0x45cd424c (98 bytes).
 * Source SHA256 ebb6068627a479253ab0696b9eecaff9e83f93693509c37ee0275732a4c804ed.
 * PUA values are original icon IDs; transport conversion is not established.
 * See fidelity/editor-firmware-study/symbol-palette-verification.json. */
public final class OriginalSymbolPalette {
    public static final int COLUMNS=7,ROWS=7,SIZE=49;
    private static final int[] VALUES={
        0x002e,0x003f,0x0021,0x002c,0x003a,0x003b,0x002d,
        0x0027,0x0022,0x002f,0x0028,0x0029,0xeea9,0xeeb4,
        0xeead,0xeeb0,0xeeb2,0xeeb1,0xeea5,0xeeae,0xeea8,
        0xeeaf,0xeea7,0xeeab,0x002b,0x002a,0x003d,0x005c,
        0x0040,0x0026,0x0025,0x003c,0x003e,0x0023,0x000a,
        0x2029,0x005f,0x00a3,0x0024,0x20ac,0x00a2,0x00a5,
        0x00a7,0x03c2,0x00a9,0x00ae,0x00a4,0x00bf,0x00a1};
    private OriginalSymbolPalette(){}
    public static int codePoint(int index){if(index<0||index>=SIZE)throw new IndexOutOfBoundsException();return VALUES[index];}
    public static int iconId(int index){int value=codePoint(index);return value>=0xeea5&&value<=0xeeb4?value:0;}
    /** null deliberately prevents sending private pictograms without a proven conversion. */
    public static String plainText(int index){return iconId(index)==0?String.valueOf((char)codePoint(index)):null;}
}
