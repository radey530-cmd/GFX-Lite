package com.example.shizuku;

import android.os.Bundle;

interface IGfxShellService {
    void destroy() = 16777114;

    Bundle execCommand(String command) = 1;
    String readFileText(String path) = 2;
    Bundle listFilesRecursive(String directory) = 3;
    byte[] readFileChunk(String path, long offset, int length) = 4;
    boolean writeFileChunk(String path, long offset, in byte[] data, boolean truncate) = 5;
    long getFileLength(String path) = 6;
}
