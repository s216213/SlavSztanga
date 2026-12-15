package pl.cksslavia.slavsztanga.push

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

class NoopPushRegistrar @Inject constructor() : PushRegistrar {
    override fun start(onToken: (String) -> Unit) = Unit
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PushModule {
    @Binds
    @Singleton
    abstract fun bind(impl: NoopPushRegistrar): PushRegistrar
}
