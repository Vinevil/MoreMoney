# Already-enqueued periodic work persists this class name. WorkManager invokes this constructor.
-keep,allowoptimization class com.moremoney.app.platform.RecurringPostingWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Room derives the generated implementation name from this class at runtime.
-keepnames class com.moremoney.app.data.LedgerDatabase
-keep,allowoptimization class com.moremoney.app.data.LedgerDatabase_Impl {
    public <init>();
}

# Hilt and Glance contribute consumer rules. Android preserves app/widget manifest components.

-keep class ai.onnxruntime.** { *; }
