package dev.daniel.healthexport;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.List;

/** Shell-only, read-only result files. Manifest requires the signature-level DUMP permission. */
public final class ResultsProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "markdown".equals(uri.getLastPathSegment()) ? "text/markdown" : "application/json"; }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!mode.equals("r")) throw new FileNotFoundException("Read only");
        try {
            List<String> p = uri.getPathSegments();
            if (p.size()!=3 || !p.get(0).equals("jobs")) throw new IllegalArgumentException();
            String id = p.get(1).equals("latest") ? Jobs.latest(getContext()) : Jobs.validId(p.get(1));
            String file;
            switch (p.get(2)) { case "status": file="status.json"; break; case "result": file="result.json"; break; case "markdown": file="result.md"; break; default: throw new IllegalArgumentException(); }
            return ParcelFileDescriptor.open(new File(Jobs.dir(getContext(),id),file),ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (Exception e) { throw new FileNotFoundException("Result not found"); }
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o) { throw new UnsupportedOperationException("Use content read"); }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
}
