package dev.k770.nativeui.phone;

/** A sentinel provider identity. Selection must neither consult it nor propagate it. */
final class ContactCardStore {
    static final class Source {
        boolean matches(ContactCard card) { throw new AssertionError("Provider access"); }
    }
}
