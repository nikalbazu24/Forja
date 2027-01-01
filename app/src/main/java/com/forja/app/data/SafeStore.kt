package com.forja.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update

private val writes = MutableStateFlow(0)

/**
 * DataStore 1.1 puede perder un aviso: si alguien empieza a mirar justo mientras se guarda, se queda con el valor viejo
 * (corregido por Google en la 1.3, que pide un Kotlin más nuevo). Aquí, tras cada guardado, todos vuelven a leer.
 */
internal class SafeStore(private val inner: DataStore<Preferences>) : DataStore<Preferences> {
    @OptIn(ExperimentalCoroutinesApi::class)
    override val data: Flow<Preferences> get() = writes.flatMapLatest { inner.data }.distinctUntilChanged()
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        try { inner.updateData(transform) } finally { writes.update { it + 1 } }
}
