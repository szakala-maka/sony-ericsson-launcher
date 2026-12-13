package dev.k770.nativeui.files;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** SAF only; no filesystem paths, legacy storage permissions, or Android browser widgets. */
final class SafFiles implements FilesTransfer.Store {
    final ContentResolver resolver;
    final CancellationSignal cancellation;
    private static final String[] COLUMNS={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS,Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};
    SafFiles(ContentResolver resolver){this(resolver,null);}
    SafFiles(ContentResolver resolver,CancellationSignal cancellation){this.resolver=resolver;this.cancellation=cancellation;}
    static String identity(Uri uri) {return uri.getAuthority()+"\n"+DocumentsContract.getDocumentId(uri);}
    private FilesTransfer.Info row(Cursor cursor,Uri uri) throws IOException {
        if(cursor.isNull(0)||cursor.isNull(1)||cursor.isNull(2))throw new IOException("Provider returned incomplete document metadata.");
        String mime=cursor.getString(2);int flags=cursor.getInt(3);
        boolean directory=Document.MIME_TYPE_DIR.equals(mime);
        boolean regular=!directory&&(flags&Document.FLAG_VIRTUAL_DOCUMENT)==0
                &&(android.os.Build.VERSION.SDK_INT<29||(flags&Document.FLAG_PARTIAL)==0);
        return new FilesTransfer.Info(uri.toString(),identity(uri),cursor.getString(1),mime,
                cursor.isNull(4)?-1:cursor.getLong(4),cursor.isNull(5)?-1:cursor.getLong(5),
                directory,regular,(flags&Document.FLAG_SUPPORTS_WRITE)!=0,(flags&Document.FLAG_SUPPORTS_DELETE)!=0,
                (flags&Document.FLAG_DIR_SUPPORTS_CREATE)!=0);
    }
    private void complete(Cursor cursor) throws IOException {
        Bundle extras=cursor.getExtras();
        if(extras!=null&&(extras.getBoolean(DocumentsContract.EXTRA_LOADING,false)||extras.getString(DocumentsContract.EXTRA_ERROR)!=null))
            throw new IOException("Provider listing is incomplete or still loading. Refresh before retrying.");
    }
    @Override public FilesTransfer.Info info(String value) throws Exception {
        Uri uri=Uri.parse(value);
        try(Cursor cursor=resolver.query(uri,COLUMNS,null,null,null,cancellation)) {
            if(cursor==null||!cursor.moveToFirst())throw new FileNotFoundException("Document or provider is unavailable. Go up or choose a folder again.");
            complete(cursor);
            if(!DocumentsContract.getDocumentId(uri).equals(cursor.getString(0)))
                throw new IOException("Provider returned a different document.");
            return row(cursor,uri);
        }
    }
    @Override public List<FilesTransfer.Info> children(String folder) throws Exception {return children(folder,null);}
    List<FilesTransfer.Info> children(String folder,FilesTransfer.RowCheck check) throws Exception {
        Uri parent=Uri.parse(folder),children=DocumentsContract.buildChildDocumentsUriUsingTree(parent,DocumentsContract.getDocumentId(parent));
        List<FilesTransfer.Info> result=new ArrayList<>();
        try(Cursor cursor=resolver.query(children,COLUMNS,null,null,null,cancellation)) {
            if(cursor==null)throw new IOException("Provider returned no listing. Choose a folder again.");
            if(check!=null)complete(cursor);
            while(cursor.moveToNext()) {
                if(cancellation!=null)cancellation.throwIfCanceled();
                if(cursor.isNull(0))throw new IOException("Provider returned an unknown document identity.");
                result.add(row(cursor,DocumentsContract.buildDocumentUriUsingTree(parent,cursor.getString(0))));
                if(check!=null)check.check(result);
            }
            complete(cursor);
        }
        return result;
    }
    @Override public String create(String folder,String mime,String name) throws Exception {
        Uri parent=Uri.parse(folder),value=DocumentsContract.createDocument(resolver,parent,mime,name);
        if(value!=null&&!Objects.equals(parent.getAuthority(),value.getAuthority()))
            throw new IOException("Provider returned a destination from another authority. Nothing was written; inspect the folder.");
        return value==null?null:value.toString();
    }
    @Override public InputStream read(String value) throws Exception {
        ParcelFileDescriptor fd=resolver.openFileDescriptor(Uri.parse(value),"r",cancellation);
        if(fd==null)throw new IOException("Provider returned no source descriptor.");
        return new ParcelFileDescriptor.AutoCloseInputStream(fd){
            @Override public void close() throws IOException {
                IOException failure=null;try{fd.checkError();}catch(IOException e){failure=e;}
                try{super.close();}catch(IOException e){if(failure==null)failure=e;else failure.addSuppressed(e);}
                if(failure!=null)throw failure;
            }
        };
    }
    @Override public OutputStream write(String value) throws Exception {
        ParcelFileDescriptor fd=resolver.openFileDescriptor(Uri.parse(value),"wt",cancellation);
        if(fd==null)throw new IOException("Provider returned no destination descriptor.");
        return new ParcelFileDescriptor.AutoCloseOutputStream(fd){
            @Override public void close() throws IOException {
                IOException failure=null;try{flush();fd.checkError();}catch(IOException e){failure=e;}
                try{super.close();}catch(IOException e){if(failure==null)failure=e;else failure.addSuppressed(e);}
                if(failure!=null)throw failure;
            }
        };
    }
    @Override public boolean delete(String value) throws Exception {return DocumentsContract.deleteDocument(resolver,Uri.parse(value));}
}
