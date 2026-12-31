package pvz.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pvz.app.data.AppDb
import pvz.app.data.ScheduleRepository

class App : Application() {

    val repo: ScheduleRepository by lazy {
        ScheduleRepository(this, AppDb.build(this).scheduleDao())
    }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { repo.ensurePin() }
    }
}
