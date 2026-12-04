# Saved profiles are read back with ObjectInputStream, so class and field names must stay.
-keep class de.blinkt.openvpn.VpnProfile { *; }
-keep class de.blinkt.openvpn.core.Connection { *; }
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Native methods are looked up by name from the C code.
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy

# Profile encryption (Tink) reads protobuf fields by reflection.
-keep class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite { *; }
