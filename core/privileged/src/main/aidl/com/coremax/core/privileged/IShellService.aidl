package com.coremax.core.privileged;

import android.os.Bundle;

interface IShellService {
    // Código reservado pelo Shizuku para encerrar o UserService.
    void destroy() = 16777114;

    void exit() = 1;

    // Executa argv diretamente (sem shell intermediário, portanto sem interpretação de
    // metacaracteres). Retorna Bundle com "exit", "out" e "err".
    Bundle exec(in String[] argv, long timeoutMs) = 2;
}
