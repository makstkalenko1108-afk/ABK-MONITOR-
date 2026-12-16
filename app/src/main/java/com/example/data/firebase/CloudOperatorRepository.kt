package com.example.data.firebase

enum class UserRoleKind(val level: Int, val labelUk: String) {
    USER(0, "Глядач"),
    OPERATOR(1, "Оператор"),
    ADMIN(2, "Адмін"),
    MAIN_ADMIN(3, "Головний адмін («узшник»)")
}
