package com.coremax.engine

/**
 * Proteção de componentes essenciais. Pacotes daqui NUNCA são desativados ou restringidos
 * pelo COREMAX, nem por ação manual do usuário.
 */
object ProtectedPackages {

    private val exact = setOf(
        // Núcleo do sistema
        "android", "com.android.systemui", "com.android.settings", "com.android.shell",
        "com.android.phone", "com.android.server.telecom", "com.android.incallui", "com.android.dialer",
        "com.android.mms.service", "com.android.bluetooth", "com.android.nfc", "com.android.se",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.android.externalstorage", "com.android.keychain", "com.android.location.fused",
        "com.android.inputdevices", "com.android.wallpaperbackup", "com.android.certinstaller",
        "com.android.emergency", "com.google.android.cellbroadcastreceiver", "com.android.cellbroadcastreceiver",
        // Google Play Services (autenticação, notificações push, localização)
        "com.google.android.gms", "com.google.android.gsf", "com.android.vending",
        "com.google.android.ext.services", "com.google.android.webview", "com.android.webview",
        "com.google.android.inputmethod.latin",
        // Xiaomi / HyperOS
        "com.miui.home", "com.miui.securitycenter", "com.miui.securitycore", "com.lbe.security.miui",
        "com.xiaomi.account", "com.miui.core", "com.miui.system", "com.miui.rom", "com.miui.powerkeeper",
        "com.xiaomi.xmsf", "com.miui.guardprovider", "com.xiaomi.finddevice", "com.miui.cloudservice",
        // Samsung / One UI
        "com.sec.android.app.launcher", "com.samsung.android.knox.containercore", "com.sec.android.app.SecSetupWizard",
        "com.samsung.android.providers.context", "com.samsung.android.incallui",
        // Motorola, OnePlus, Pixel
        "com.motorola.launcher3", "net.oneplus.launcher", "com.google.android.apps.nexuslauncher",
        // Ferramentas usadas pelo próprio COREMAX
        "moe.shizuku.privileged.api",
    )

    private val prefixes = listOf(
        "com.android.providers.", "com.android.networkstack", "com.google.android.networkstack",
        "com.android.server.", "com.qualcomm.", "com.qti.", "vendor.", "com.android.ims", "org.codeaurora.",
        "com.mediatek.", "com.samsung.android.knox", "com.android.wifi", "com.google.android.wifi",
        "com.android.connectivity", "com.google.android.connectivity", "com.android.cts.",
        "com.android.modulemetadata", "com.google.android.modulemetadata", "com.android.adservices",
        "com.android.ondevicepersonalization", "com.android.rkpdapp", "com.google.android.rkpdapp",
    )

    /** Retorna o motivo da proteção, ou null quando o pacote não é protegido. */
    fun reason(pkg: String, ownPackage: String, isPersistent: Boolean, defaultApps: Set<String>): String? = when {
        pkg == ownPackage -> "É o próprio COREMAX."
        isPersistent -> "Processo persistente do sistema."
        pkg in defaultApps -> "App padrão em uso (tela inicial, teclado, telefone ou SMS)."
        pkg in exact -> "Componente essencial do sistema ou do fabricante."
        prefixes.any { pkg.startsWith(it) } -> "Serviço crítico do sistema (rede, telefonia, provedores)."
        else -> null
    }
}
