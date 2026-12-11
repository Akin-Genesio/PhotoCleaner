package dev.photocleaner.domain.repository

/** What the app remembers about the vault. */
interface VaultSettings {
    /** True once the user has read what the vault does and does not protect, so it is not shown again. */
    var noticeAccepted: Boolean
}
