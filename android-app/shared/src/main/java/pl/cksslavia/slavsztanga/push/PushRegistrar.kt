package pl.cksslavia.slavsztanga.push

interface PushRegistrar {
    fun start(onToken: (String) -> Unit)
}
