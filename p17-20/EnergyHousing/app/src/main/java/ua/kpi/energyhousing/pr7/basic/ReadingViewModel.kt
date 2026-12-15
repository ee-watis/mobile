package ua.kpi.energyhousing.pr7.basic

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

/**
 * ПР7, базовий рівень: найпростіша ViewModel з двома значеннями у LiveData –
 * текстом, який вводить користувач, і збереженим показанням лічильника.
 * ViewModel переживає поворот екрана, тому введене значення не втрачається.
 */
class ReadingViewModel : ViewModel() {
    // Приватні MutableLiveData змінює тільки ViewModel, назовні – лише LiveData для читання
    private val _input = MutableLiveData("")
    val input: LiveData<String> = _input

    private val _saved = MutableLiveData<Double?>(null)
    val saved: LiveData<Double?> = _saved

    val tariff = 4.32

    fun onInputChange(value: String) { _input.value = value }

    /** Зберегти показання; повертає true, якщо число коректне. */
    fun save(): Boolean {
        val v = _input.value?.replace(',', '.')?.toDoubleOrNull() ?: return false
        _saved.value = v
        return true
    }
}
