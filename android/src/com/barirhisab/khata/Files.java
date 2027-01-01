package com.barirhisab.khata;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** শেয়ার করার ছবি অন্য অ্যাপকে (Messenger ইত্যাদি) পড়তে দেয়। শুধু cache/share ফোল্ডারের ফাইল। */
public class Files extends ContentProvider {
  static File dir(Context c) { File d = new File(c.getCacheDir(), "share"); d.mkdirs(); return d; }
  static Uri uri(String name) { return new Uri.Builder().scheme("content").authority("com.barirhisab.khata.files").appendPath(name).build(); }
  private File file(Uri u) throws FileNotFoundException {
    String n = u.getLastPathSegment();
    if (n == null || !n.matches("[\\w.-]+") || n.startsWith(".")) throw new FileNotFoundException();
    return new File(dir(getContext()), n);
  }
  @Override public boolean onCreate() { return true; }
  @Override public String getType(Uri u) { return "image/png"; }
  @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY); }
  @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    if (p == null) p = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
    MatrixCursor c = new MatrixCursor(p);
    try { File f = file(u); Object[] r = new Object[p.length];
      for (int i = 0; i < p.length; i++) r[i] = OpenableColumns.DISPLAY_NAME.equals(p[i]) ? f.getName() : OpenableColumns.SIZE.equals(p[i]) ? (Object) f.length() : null;
      c.addRow(r);
    } catch (FileNotFoundException e) { /* খালি ফল */ }
    return c;
  }
  @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
  @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
  @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
