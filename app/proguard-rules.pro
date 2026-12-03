# Room, WorkManager and Compose ship their own consumer rules.
# Keep the worker class name stable so scheduled work survives app updates.
-keep class com.gappulse.app.worker.SyncWorker { *; }

# Keep line numbers for readable crash logs.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
