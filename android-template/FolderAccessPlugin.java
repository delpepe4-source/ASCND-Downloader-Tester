
package com.ascnd.downloadertester;

import android.content.Intent;
import androidx.activity.result.ActivityResult;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.database.Cursor;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@CapacitorPlugin(name = "FolderAccess")
public class FolderAccessPlugin extends Plugin {

    private static final int FOLDER_REQUEST = 8101;

    private PluginCall folderCall;

    private final ExecutorService executor =
        Executors.newFixedThreadPool(2);

    @PluginMethod
    public void chooseFolder(PluginCall call) {
        folderCall = call;

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION |
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        );

        startActivityForResult(call, intent, "folderSelected");
    }

    @com.getcapacitor.annotation.ActivityCallback
    private void folderSelected(
        PluginCall call,
        ActivityResult result
    ) {
        if (result.getResultCode() != android.app.Activity.RESULT_OK) {
            call.reject("Folder selection cancelled.");
            return;
        }

        Intent data = result.getData();

        if (data == null || data.getData() == null) {
            call.reject("No folder was selected.");
            return;
        }

        Uri uri = data.getData();

        int flags =
            data.getFlags() &
            (Intent.FLAG_GRANT_READ_URI_PERMISSION |
             Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

        getContext().getContentResolver()
            .takePersistableUriPermission(uri, flags);

        JSObject response = new JSObject();
        response.put("folderUri", uri.toString());

        call.resolve(response);
    }

    @PluginMethod
    public void downloadImage(PluginCall call) {
        String folderUriString = call.getString("folderUri");
        String relativePath = call.getString("relativePath");
        String imageUrl = call.getString("url");

        if (folderUriString == null ||
            relativePath == null ||
            imageUrl == null) {
            call.reject("Missing download information.");
            return;
        }

        executor.execute(() -> {
            try {
                Uri treeUri = Uri.parse(folderUriString);

                Uri baseFolder = createDirectory(
                    treeUri,
                    "ASCND"
                );

                baseFolder = createDirectory(
                    baseFolder,
                    "assets"
                );

                baseFolder = createDirectory(
                    baseFolder,
                    "exercises"
                );

                String[] parts = relativePath.split("/");
                Uri currentFolder = baseFolder;

                for (int i = 0; i < parts.length - 1; i++) {
                    if (!parts[i].isEmpty()) {
                        currentFolder = createDirectory(
                            currentFolder,
                            parts[i]
                        );
                    }
                }

                String fileName = parts[parts.length - 1];

                Uri existing = findChild(
                    currentFolder,
                    fileName
                );

                if (existing != null) {
                    try (Cursor cursor = getContext()
                        .getContentResolver()
                        .query(existing, null, null, null, null)) {

                        if (cursor != null &&
                            cursor.moveToFirst()) {

                            int sizeIndex = cursor.getColumnIndex(
                                DocumentsContract.Document.COLUMN_SIZE
                            );

                            if (sizeIndex >= 0 &&
                                cursor.getLong(sizeIndex) > 0) {

                                JSObject response = new JSObject();
                                response.put("status", "existing");
                                call.resolve(response);
                                return;
                            }
                        }
                    }
                }

                String tempName = fileName + ".part";

                Uri tempFile = findChild(
                    currentFolder,
                    tempName
                );

                if (tempFile != null) {
                    DocumentsContract.deleteDocument(
                        getContext().getContentResolver(),
                        tempFile
                    );
                }

                tempFile = DocumentsContract.createDocument(
                    getContext().getContentResolver(),
                    currentFolder,
                    "application/octet-stream",
                    tempName
                );

                if (tempFile == null) {
                    throw new Exception("Could not create temporary file.");
                }

                HttpURLConnection connection =
                    (HttpURLConnection) new URL(imageUrl)
                        .openConnection();

                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                connection.setRequestMethod("GET");

                if (connection.getResponseCode() != 200) {
                    throw new Exception(
                        "HTTP error: " + connection.getResponseCode()
                    );
                }

                long totalBytes = 0;

                try (
                    InputStream input = connection.getInputStream();
                    OutputStream output = getContext()
                        .getContentResolver()
                        .openOutputStream(tempFile, "wt")
                ) {
                    if (output == null) {
                        throw new Exception("Cannot open output file.");
                    }

                    byte[] buffer = new byte[16384];
                    int count;

                    while ((count = input.read(buffer)) != -1) {
                        output.write(buffer, 0, count);
                        totalBytes += count;
                    }
                } finally {
                    connection.disconnect();
                }

                if (totalBytes <= 0) {
                    throw new Exception("Downloaded file is empty.");
                }

                Uri savedFile = DocumentsContract.renameDocument(
                    getContext().getContentResolver(),
                    tempFile,
                    fileName
                );

                if (savedFile == null) {
                    throw new Exception("Could not finalize downloaded file.");
                }

                JSObject response = new JSObject();
                response.put("status", "downloaded");
                response.put("bytes", totalBytes);

                call.resolve(response);

            } catch (Exception error) {
                call.reject(error.getMessage(), error);
            }
        });
    }

    
private Uri createDirectory(Uri parent, String name)
    throws Exception {

    Uri existing = findChild(parent, name);

    if (existing != null) {
        return existing;
    }

    String parentId = DocumentsContract.getDocumentId(parent);

    Uri parentDocument = DocumentsContract.buildDocumentUriUsingTree(
        parent,
        parentId
    );

    Uri created = DocumentsContract.createDocument(
        getContext().getContentResolver(),
        parentDocument,
        DocumentsContract.Document.MIME_TYPE_DIR,
        name
    );

    if (created == null) {
        throw new Exception(
            "Could not create directory: " + name
        );
    }

    return created;
}


    private Uri findChild(Uri parent, String name) {
        try {
            String documentId =
                DocumentsContract.getDocumentId(parent);

            Uri childrenUri =
                DocumentsContract.buildChildDocumentsUriUsingTree(
                    parent,
                    documentId
                );

            try (Cursor cursor = getContext()
                .getContentResolver()
                .query(
                    childrenUri,
                    new String[] {
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME
                    },
                    null,
                    null,
                    null
                )) {

                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        String displayName = cursor.getString(1);

                        if (name.equals(displayName)) {
                            String childId = cursor.getString(0);

                            return DocumentsContract
                                .buildDocumentUriUsingTree(
                                    parent,
                                    childId
                                );
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        return null;
    }
}
