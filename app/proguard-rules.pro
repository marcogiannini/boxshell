# JSch carica gli algoritmi per nome: vanno tenuti.
-keep class com.jcraft.jsch.jce.** { *; }
-keep class com.jcraft.jsch.bc.** { *; }
-keep class com.jcraft.jsch.jzlib.** { *; }
-keep class com.jcraft.jsch.jbcrypt.** { *; }
-keep class com.jcraft.jsch.DH* { *; }
-keep class com.jcraft.jsch.UserAuth* { *; }
-keep class com.jcraft.jsch.CipherNone { *; }

# Dipendenze facoltative che su Android non esistono e che BoxShell non usa.
-dontwarn org.ietf.jgss.**
-dontwarn org.newsclub.net.unix.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.slf4j.**
-dontwarn com.sun.jna.**
-dontwarn javax.naming.**
-dontwarn java.lang.management.**
