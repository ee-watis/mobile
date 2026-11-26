package ua.kpi.energyhousing

/** Практичні заняття, екрани яких містить застосунок. */
enum class Practice(val short: String, val title: String) {
    PR1("ПР1", "Hello World і моніторинг"),
    PR2("ПР2", "Розрахунок енергоспоживання"),
    PR3("ПР3", "Режими роботи комплексу"),
    PR4("ПР4", "Вхід і реєстрація мешканця"),
    PR5("ПР5", "Меню та навігація"),
    PR6("ПР6", "Форми з валідацією"),
    PR7("ПР7", "MVVM: ViewModel і StateFlow"),
    PR8("ПР8", "Room: база показань"),
}

/** Рівні складності завдань (як у методичці). */
enum class Level(val title: String) {
    BASIC("Базовий"),
    MEDIUM("Середній"),
    ADVANCED("Просунутий"),
}
