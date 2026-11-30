package com.andplay.app.shizuku;

import android.os.Bundle;
import com.andplay.app.shizuku.ICarInput;

interface IEmbeddedHelper {
    ICarInput getCarInput();
    Bundle runCommand(String command, long timeoutMs);
}
