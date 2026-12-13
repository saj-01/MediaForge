package com.mediaforge.app.templates

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TemplatesViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TemplatesRepository(application.applicationContext)

    val templates: StateFlow<List<CommandTemplate>> = repository.templatesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TemplateJsonCodec.defaultTemplates()
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultsSeeded()
        }
    }

    fun saveTemplate(
        existingId: String?,
        title: String,
        description: String,
        outputExtension: String,
        flags: String
    ) {
        viewModelScope.launch {
            val template = if (existingId != null) {
                CommandTemplate(
                    id = existingId,
                    title = title,
                    description = description,
                    outputExtension = outputExtension,
                    flags = flags
                )
            } else {
                CommandTemplate(
                    title = title,
                    description = description,
                    outputExtension = outputExtension,
                    flags = flags
                )
            }
            repository.upsertTemplate(template)
        }
    }

    fun deleteTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteTemplate(templateId)
        }
    }
}
