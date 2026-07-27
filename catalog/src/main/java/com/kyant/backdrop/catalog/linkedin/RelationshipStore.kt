package com.kyant.backdrop.catalog.linkedin

import com.kyant.backdrop.catalog.network.models.PersonRelationship
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Viewer-scoped in-memory relationship source shared by Find and open profiles. */
internal object RelationshipStore {
    private val mutableRelationships = MutableStateFlow<Map<String, PersonRelationship>>(emptyMap())
    val relationships: StateFlow<Map<String, PersonRelationship>> = mutableRelationships.asStateFlow()

    fun update(userId: String, relationship: PersonRelationship) {
        if (userId.isBlank()) return
        mutableRelationships.value = mutableRelationships.value + (userId to relationship)
    }

    fun clear() {
        mutableRelationships.value = emptyMap()
    }
}
