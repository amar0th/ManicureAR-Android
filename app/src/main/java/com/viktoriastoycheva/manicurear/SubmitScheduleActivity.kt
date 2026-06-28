package com.viktoriastoycheva.manicurear

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.viktoriastoycheva.manicurear.models.AvailabilityRequest
import com.viktoriastoycheva.manicurear.models.StaffAvailability
import com.viktoriastoycheva.manicurear.network.ApiClient
import com.viktoriastoycheva.manicurear.utils.SessionManager
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import retrofit2.Callback
import retrofit2.Call
import retrofit2.Response

class SubmitScheduleActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager

    // UI refs
    private lateinit var tvDateValue: TextView
    private lateinit var tvStartValue: TextView
    private lateinit var tvEndValue: TextView
    private lateinit var btnSubmit: Button
    private lateinit var progressBar: ProgressBar

    // Picked values - null until user selects
    private var pickedDate: Triple<Int, Int, Int>? = null // year, month, day
    private var startHour = -1
    private var startMinute = -1
    private var endHour = -1
    private var endMinute = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_submit_schedule)

        sessionManager = SessionManager(this)

        // Client-side role guard (also enforced on the backend)
        val role = sessionManager.getRole()
        if (role != "ROLE_MANICURIST" && role != "ROLE_ADMIN") {
            Toast.makeText(this, "Access denied", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        tvDateValue = findViewById(R.id.tvDateValue)
        tvStartValue = findViewById(R.id.tvStartValue)
        tvEndValue = findViewById(R.id.tvEndValue)
        btnSubmit = findViewById(R.id.btnSubmit)
        progressBar = findViewById(R.id.progressBar)

        findViewById<Button>(R.id.btnPickDate).setOnClickListener { showDatePicker() }
        findViewById<Button>(R.id.btnPickStart).setOnClickListener { showTimePicker(isStart = true) }
        findViewById<Button>(R.id.btnPickEnd).setOnClickListener { showTimePicker(isStart = false) }
        btnSubmit.setOnClickListener { validateAndSubmit() }
}
        private fun showDatePicker() {
            val today = Calendar.getInstance()
            DatePickerDialog(
                this,
                { _, year, month, day ->
                    pickedDate = Triple(year, month, day)
                    tvDateValue.text = "%04d-%02d-%02d".format(year, month + 1, day)
                },
                today.get(Calendar.YEAR),
                today.get(Calendar.MONTH),
                today.get(Calendar.DAY_OF_MONTH)
            ).apply { datePicker.minDate = today.timeInMillis }.show()
        }

    private fun showTimePicker(isStart: Boolean) {
        val now = Calendar.getInstance()
        TimePickerDialog(
            this,
            { _, hour, minute ->
                if(isStart) {
                    startHour = hour
                    startMinute = minute
                    tvStartValue.text = "%02d:%02d".format(hour, minute)
                } else {
                    endHour = hour
                    endMinute = minute
                    tvEndValue.text = "%02d:%02d".format(hour, minute)
                }
            },
            now.get(Calendar.HOUR_OF_DAY), 0, true // 24-hour clock
        ).show()
    }

    private fun validateAndSubmit() {
        val (year, month, day) = pickedDate ?: run { toast("Please select a date"); return }
        if (startHour == -1) { toast("Please select a start time"); return}
        if (endHour == -1) { toast("Please select an end time"); return}

        val start = LocalDateTime.of(year, month+1, day, startHour, startMinute)
        val end = LocalDateTime.of(year, month+1, day, endHour, endMinute)

        if (!start.isBefore(end)) {
            toast("End time must me after start time")
            return
        }

        val fmt = DateTimeFormatter.ISO_LOCAL_DATE_TIME // e.g. 2026-05-24T10:00:00
        val request = AvailabilityRequest(
            manicuristId = sessionManager.getUserId(),
            startTime = start.format(fmt),
            endTime = end.format(fmt)
        )

        setLoading(true)
        ApiClient.instance.submitAvailability(request).enqueue(object : Callback<StaffAvailability> {
            override fun onResponse(
                call: Call<StaffAvailability>,
                response: Response<StaffAvailability>
            ) {
                setLoading(false)
                when (response.code()) {
                    201 -> { toast("Availability submitted!"); finish() }
                    409 -> toast("Conflicts with an existing window - pick a different time")
                    400 -> toast("Invalid time range")
                    403 -> toast("Access denied")
                    else -> toast("Submission failed (${response.code()})")
                }
            }
            override fun onFailure(call: Call<StaffAvailability>, t: Throwable) {
                setLoading(false)
                toast("Network error: ${t.message}")
            }
        })
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        btnSubmit.isEnabled = !loading
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

