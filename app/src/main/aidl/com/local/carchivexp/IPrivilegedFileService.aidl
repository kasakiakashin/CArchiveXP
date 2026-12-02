package com.local.carchivexp;

import com.local.carchivexp.RemoteFileEntry;

interface IPrivilegedFileService {
    List<RemoteFileEntry> listFiles(String path) = 1;
    boolean exists(String path) = 2;
    boolean isDirectory(String path) = 3;
    boolean mkdirs(String path) = 4;
    boolean deleteRecursively(String path) = 5;
    boolean renameTo(String oldPath, String newPath) = 6;
    // conflictMode: 0 = OVERWRITE, 1 = SKIP, 2 = KEEP_BOTH
    boolean copyPath(String srcPath, String dstPath, int conflictMode) = 7;
    boolean movePath(String srcPath, String dstPath, int conflictMode) = 8;
    RemoteFileEntry stat(String path) = 9;

    // Código de transação reservado pelo Shizuku para destruir o UserService
    void destroy() = 16777114;
}
