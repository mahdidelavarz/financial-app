package ir.finosha.data.sms

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.Telephony
import dagger.hilt.android.AndroidEntryPoint
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.data.toDomain
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One shared watch covers all opted-in accounts. Content triggers are one-shot and do not survive reboot. */
internal object SmsJobs {
    const val WATCH = 251
    private const val REPAIR = 252
    private fun scheduler(context: Context) = requireNotNull(context.getSystemService(JobScheduler::class.java))
    private fun builder(context: Context, job: Int) =
        JobInfo.Builder(job, ComponentName(context, SmsInboxJob::class.java))

    fun watch(context: Context): Boolean {
        val trigger = JobInfo.TriggerContentUri(Telephony.Sms.CONTENT_URI,
            JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS)
        val job = builder(context, WATCH).addTriggerContentUri(trigger)
            .setTriggerContentUpdateDelay(1500).setTriggerContentMaxDelay(8000).build()
        return scheduler(context).schedule(job) == JobScheduler.RESULT_SUCCESS
    }

    fun enable(context: Context): Boolean = try {
        val periodic = builder(context, REPAIR).setPeriodic(15 * 60_000L).setPersisted(true).build()
        scheduler(context).schedule(periodic) == JobScheduler.RESULT_SUCCESS && watch(context)
    } catch (_: RuntimeException) {
        false
    }

    fun repair(context: Context) {
        if (scheduler(context).getPendingJob(WATCH) == null) watch(context)
    }

    fun cancel(context: Context) {
        scheduler(context).cancel(WATCH)
        scheduler(context).cancel(REPAIR)
    }
}

@AndroidEntryPoint
class SmsInboxJob : JobService() {
    @Inject lateinit var database: FinanceDatabase
    @Inject internal lateinit var importer: MehrImporter
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val running = mutableMapOf<Int, Job>()
    private val lock = Mutex()

    override fun onStartJob(params: JobParameters): Boolean {
        running[params.jobId] = scope.launch {
            var rearm = false
            try {
                lock.withLock {
                    val store = SmsSources(applicationContext)
                    if (!store.allowed()) return@withLock
                    for (id in store.liveIds()) {
                        try {
                            val live = store.window(id) ?: continue
                            val account = database.ledgerDao().account(id)?.toDomain() ?: continue
                            val source = store.binding(account) ?: continue
                            store.scan(account, source, importer, live)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Leave this account's checkpoint untouched and continue with others.
                        }
                    }
                    rearm = store.liveIds().isNotEmpty() && store.allowed()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No checkpoint advance on failure. The periodic pass can retry.
                rearm = false
            } finally {
                if (isActive) {
                    running.remove(params.jobId)
                    jobFinished(params, false)
                    if (rearm) runCatching {
                        if (params.jobId == SmsJobs.WATCH) SmsJobs.watch(this@SmsInboxJob)
                        else SmsJobs.repair(this@SmsInboxJob)
                    }
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
