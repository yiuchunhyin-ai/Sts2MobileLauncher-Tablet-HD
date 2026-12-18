package androidx.core.content;

import android.content.ContentProvider;
import android.content.Context;
import android.net.Uri;
import java.io.File;

public abstract class FileProvider extends ContentProvider {
    public static Uri getUriForFile(Context context, String authority, File file) { return null; }
}
