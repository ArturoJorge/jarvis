package com.arturojorge.jarvis.tomorrow

import android.content.Intent
import android.provider.AlarmClock
import java.time.LocalTime

fun setAlarmIntent(time: LocalTime, label: String): Intent =
    Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, time.hour)
        .putExtra(AlarmClock.EXTRA_MINUTES, time.minute)
        .putExtra(AlarmClock.EXTRA_MESSAGE, label)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
