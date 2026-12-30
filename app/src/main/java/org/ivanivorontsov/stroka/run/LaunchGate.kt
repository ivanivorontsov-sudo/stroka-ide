package org.ivanivorontsov.stroka.run

/**
 * Согласование «движок готов» ↔ «есть что запускать» без гонок.
 *
 * Раньше JsRunner клал скрипт в pending и ждал onPageFinished. Если событие приходило для
 * промежуточной пустой страницы (about:blank) или повторно, скрипт мог выполниться не там
 * или потеряться — запуск «зависал» на «выполняется…», в том числе при самом первом запуске.
 *
 * Правила:
 *  - новый запуск (start) делает неготовым всё, что было раньше: готовность старой страницы не считается;
 *  - сигнал готовности принимается только от страницы текущего запуска (page == текущая страница);
 *  - скрипт выдаётся ровно один раз, когда есть и запуск, и готовность — в любом порядке их прихода;
 *  - отмена/остановка сбрасывает ожидающий скрипт.
 */
class LaunchGate {
    var generation = 0
        private set
    private var readyGeneration = -1
    private var pending: String? = null
    var delivered = false
        private set

    val isReady: Boolean get() = readyGeneration == generation
    val hasPending: Boolean get() = pending != null

    /** Начинает новый запуск. Возвращает номер запуска. */
    @Synchronized fun start(script: String): Int {
        generation++
        pending = script
        delivered = false
        return generation
    }

    /** Страница [page] сообщила о готовности. Возвращает скрипт, если его пора выполнить. */
    @Synchronized fun onReady(page: Int): String? {
        if (page != generation) return null
        readyGeneration = page
        return take()
    }

    /** Повторная проверка (например, после start, если страница уже готова — невозможно до start, но безопасно). */
    @Synchronized fun poll(): String? = take()

    private fun take(): String? {
        if (readyGeneration != generation) return null
        val s = pending ?: return null
        pending = null
        delivered = true
        return s
    }

    @Synchronized fun cancel() {
        generation++
        pending = null
        delivered = false
    }
}
