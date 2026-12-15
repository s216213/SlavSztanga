package pl.cksslavia.slavsztanga.push

import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

class FcmPushRegistrar @Inject constructor() : PushRegistrar {
    override fun start(onToken: (String) -> Unit) {
        FirebaseMessaging.getInstance().token.addOnSuccessListener(onToken)
    }
}

class SlavFirebaseService : FirebaseMessagingService()

@Module
@InstallIn(SingletonComponent::class)
abstract class PushModule {
    @Binds
    @Singleton
    abstract fun bind(impl: FcmPushRegistrar): PushRegistrar
}
