package com.example.xuper.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.xuper.data.DaddyLiveItem
import com.example.xuper.data.DaddyLiveManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DaddyLiveViewModel(application: Application) : AndroidViewModel(application) {
    private val _items = MutableStateFlow<List<DaddyLiveItem>>(emptyList())
    val items: StateFlow<List<DaddyLiveItem>> = _items.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _selectedGroup = MutableStateFlow("Todos")
    val selectedGroup: StateFlow<String> = _selectedGroup.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _lastFetchTimeString = MutableStateFlow("")
    val lastFetchTimeString: StateFlow<String> = _lastFetchTimeString.asStateFlow()

    init {
        loadData(forceRefresh = false)
    }

    fun setSelectedGroup(group: String) {
        _selectedGroup.value = group
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun loadData(forceRefresh: Boolean = false) {
        if (_isLoading.value) return
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val list = DaddyLiveManager.fetchItems(getApplication(), forceRefresh = forceRefresh)
                _items.value = list
                if (list.isEmpty()) {
                    _errorMessage.value = "No se pudieron cargar los canales de DaddyLive"
                } else {
                    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
                    _lastFetchTimeString.value = sdf.format(Date())
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Error cargando DaddyLive"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
