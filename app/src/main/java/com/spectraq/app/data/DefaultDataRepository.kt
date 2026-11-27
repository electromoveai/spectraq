package com.spectraq.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class DefaultDataRepository : DataRepository {
  override val data: Flow<List<String>> = flowOf(emptyList())
}
