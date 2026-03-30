package com.example.manager

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.example.manager.data.BackupManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class ExportHistoryActivity : AppCompatActivity() {

    private lateinit var toolbar: Toolbar
    private lateinit var layoutSelectionActions: View
    private lateinit var rvHistory: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var btnExportBackup: MaterialButton
    private lateinit var btnImportBackup: MaterialButton
    private lateinit var btnToggleMultiSelect: MaterialButton
    private lateinit var btnDeleteSelected: MaterialButton
    private var selectionMode = false
    private val selectedFiles = linkedSetOf<File>()
    private var historyAdapter: HistoryAdapter? = null
    private var currentMonthFolder: File? = null
    private var pendingDownloadExportUri: Uri? = null

    private val createBackupFileLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            performExportBackup(uri)
        }
    }

    private val importFromDownloadsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
        confirmImportBackup(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_export_history)

        toolbar = findViewById(R.id.toolbarHistory)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener {
            if (currentMonthFolder != null) {
                exitMonthDetail()
            } else {
                finish()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentMonthFolder != null) {
                    exitMonthDetail()
                } else {
                    finish()
                }
            }
        })

        layoutSelectionActions = findViewById(R.id.layoutSelectionActions)
        rvHistory = findViewById(R.id.rvExportHistory)
        tvEmpty = findViewById(R.id.tvEmptyHistory)
        btnExportBackup = findViewById(R.id.btnExportBackup)
        btnImportBackup = findViewById(R.id.btnImportBackup)
        btnToggleMultiSelect = findViewById(R.id.btnToggleMultiSelect)
        btnDeleteSelected = findViewById(R.id.btnDeleteSelected)
        rvHistory.layoutManager = LinearLayoutManager(this)

        btnExportBackup.setOnClickListener {
            showExportBackupOptions()
        }

        btnImportBackup.setOnClickListener {
            openImportPickerFromDownloads()
        }

        btnToggleMultiSelect.setOnClickListener {
            selectionMode = !selectionMode
            if (!selectionMode) {
                selectedFiles.clear()
            }
            updateSelectionUiState()
            historyAdapter?.setSelectionMode(selectionMode)
        }

        btnDeleteSelected.setOnClickListener {
            if (selectedFiles.isEmpty()) {
                Toast.makeText(this, "Bạn chưa chọn file nào", Toast.LENGTH_SHORT).show()
            } else {
                confirmDeleteSelected()
            }
        }

        loadMonthFolders()
    }

    private fun loadMonthFolders() {
        val directory = getExternalFilesDir(null)
        val monthFolders = directory
            ?.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("thang_", ignoreCase = true) }
            ?.sortedByDescending { it.name.removePrefix("thang_").toIntOrNull() ?: Int.MIN_VALUE }
            ?: emptyList()

        currentMonthFolder = null
        selectedFiles.clear()
        selectionMode = false

        if (monthFolders.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            tvEmpty.text = "Chưa có thư mục tháng nào"
            rvHistory.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            rvHistory.visibility = View.VISIBLE
            rvHistory.adapter = MonthAdapter(
                monthFolders = monthFolders,
                onOpenMonth = { folder -> openMonthFolder(folder) }
            )
            historyAdapter = null
        }

        toolbar.title = "KHO LƯU TRỮ FILE"
        updateSelectionUiState()
    }

    private fun openMonthFolder(monthFolder: File) {
        currentMonthFolder = monthFolder
        selectedFiles.clear()
        selectionMode = false
        loadFilesInCurrentMonth()
    }

    private fun exitMonthDetail() {
        loadMonthFolders()
    }

    private fun loadFilesInCurrentMonth() {
        val monthFolder = currentMonthFolder ?: run {
            loadMonthFolders()
            return
        }

        val files = listReportFilesRecursive(monthFolder)
            .sortedByDescending { file -> file.lastModified() }

        val monthNumber = monthFolder.name.removePrefix("thang_").toIntOrNull()
        val monthTitle = monthNumber
            ?.takeIf { it in 1..12 }
            ?.let { String.format(Locale.getDefault(), "THÁNG %02d", it) }
            ?: monthFolder.name.uppercase(Locale.getDefault())
        toolbar.title = "FILE $monthTitle"

        if (files.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            tvEmpty.text = "Tháng này chưa có file xuất"
            rvHistory.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            rvHistory.visibility = View.VISIBLE
            historyAdapter = HistoryAdapter(
                rootDirectory = monthFolder,
                files = files,
                onShare = { shareFile(it) },
                onDelete = { confirmDeleteSingle(it) },
                onOpen = { openFile(it) },
                onSelectToggle = { toggleSelection(it) }
            )
            historyAdapter?.setSelectionMode(selectionMode)
            rvHistory.adapter = historyAdapter
        }

        updateSelectionUiState()
    }

    private fun listReportFilesRecursive(directory: File): List<File> {
        val children = directory.listFiles() ?: return emptyList()
        val results = mutableListOf<File>()
        for (child in children) {
            if (child.isDirectory) {
                results.addAll(listReportFilesRecursive(child))
            } else if (child.isFile &&
                (child.name.endsWith(".csv", ignoreCase = true) || child.name.endsWith(".pdf", ignoreCase = true))
            ) {
                results.add(child)
            }
        }
        return results
    }

    private fun shareFile(file: File) {
        val uri: Uri = FileProvider.getUriForFile(this, "com.example.manager.fileprovider", file)
        val mimeType = if (file.name.endsWith(".pdf", ignoreCase = true)) "application/pdf" else "text/csv"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Chia sẻ báo cáo..."))
    }

    private fun confirmDeleteSingle(file: File) {
        AlertDialog.Builder(this)
            .setTitle("Xác nhận xóa")
            .setMessage("Bạn có chắc muốn xóa file này?\n${file.name}")
            .setPositiveButton("XÓA") { _, _ ->
                deleteFiles(listOf(file))
            }
            .setNegativeButton("HỦY", null)
            .show()
    }

    private fun confirmDeleteSelected() {
        AlertDialog.Builder(this)
            .setTitle("Xóa nhiều file")
            .setMessage("Bạn có chắc muốn xóa ${selectedFiles.size} file đã chọn?")
            .setPositiveButton("XÓA") { _, _ ->
                deleteFiles(selectedFiles.toList())
            }
            .setNegativeButton("HỦY", null)
            .show()
    }

    private fun deleteFiles(files: List<File>) {
        var deletedCount = 0
        files.forEach { file ->
            if (file.exists() && file.delete()) {
                deletedCount++
            }
        }

        if (deletedCount > 0) {
            Toast.makeText(this, "Đã xóa $deletedCount file", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Không xóa được file nào", Toast.LENGTH_SHORT).show()
        }

        selectedFiles.clear()
        selectionMode = false
        if (currentMonthFolder != null) {
            loadFilesInCurrentMonth()
        } else {
            loadMonthFolders()
        }
    }

    private fun updateSelectionUiState() {
        val inMonthDetail = currentMonthFolder != null
        layoutSelectionActions.visibility = if (inMonthDetail) View.VISIBLE else View.GONE
        btnToggleMultiSelect.text = if (selectionMode) "Hủy chọn" else "Chọn nhiều"
        btnDeleteSelected.isEnabled = selectionMode && selectedFiles.isNotEmpty()
        btnDeleteSelected.text = "Xóa đã chọn (${selectedFiles.size})"
    }

    private fun toggleSelection(file: File) {
        if (selectedFiles.contains(file)) {
            selectedFiles.remove(file)
        } else {
            selectedFiles.add(file)
        }
        updateSelectionUiState()
        historyAdapter?.setSelectedFiles(selectedFiles)
    }

    private fun openFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "com.example.manager.fileprovider", file)
        val mimeType = if (file.name.endsWith(".pdf", ignoreCase = true)) "application/pdf" else "text/csv"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Không có ứng dụng để mở file này", Toast.LENGTH_SHORT).show()
        }
    }

    private fun performExportBackup(uri: Uri) {
        lifecycleScope.launch {
            try {
                val stats = withContext(Dispatchers.IO) {
                    BackupManager.exportToUri(this@ExportHistoryActivity, uri)
                }
                pendingDownloadExportUri?.takeIf { it == uri }?.let { writtenUri ->
                    markDownloadAsComplete(writtenUri)
                    pendingDownloadExportUri = null
                }
                Toast.makeText(
                    this@ExportHistoryActivity,
                    "Export xong: ${stats.tripCount} chuyến, ${stats.additionalExpenseCount} chi phí phát sinh",
                    Toast.LENGTH_LONG
                ).show()
                maybeShareBackup(uri)
            } catch (e: Exception) {
                pendingDownloadExportUri?.takeIf { it == uri }?.let { failedUri ->
                    runCatching { contentResolver.delete(failedUri, null, null) }
                    pendingDownloadExportUri = null
                }
                Toast.makeText(this@ExportHistoryActivity, "Export lỗi: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showExportBackupOptions() {
        AlertDialog.Builder(this)
            .setTitle("Xuất dữ liệu")
            .setItems(arrayOf("Xuất nhanh vào Download/Manager", "Chọn vị trí khác")) { _, which ->
                when (which) {
                    0 -> exportBackupToDownloads()
                    1 -> {
                        val fileName = "data_manager_${SimpleDateFormat("ddMMyyyy_HHmmss", Locale.getDefault()).format(Date())}.json"
                        createBackupFileLauncher.launch(fileName)
                    }
                }
            }
            .setNegativeButton("HỦY", null)
            .show()
    }

    private fun exportBackupToDownloads() {
        try {
            val fileName = "data_manager_${SimpleDateFormat("ddMMyyyy_HHmmss", Locale.getDefault()).format(Date())}.json"
            val contentValues = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Manager")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
            }

            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                ?: throw IOException("Không tạo được file trong Downloads")

            pendingDownloadExportUri = uri
            performExportBackup(uri)
        } catch (e: Exception) {
            Toast.makeText(this, "Không xuất được vào Downloads: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun markDownloadAsComplete(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            contentResolver.update(uri, values, null, null)
        }
    }

    private fun maybeShareBackup(uri: Uri) {
        AlertDialog.Builder(this)
            .setTitle("Đã xuất dữ liệu")
            .setMessage("File backup đã lưu trong Quản lý tệp. Bạn muốn gửi luôn qua Zalo không?")
            .setPositiveButton("GỬI NGAY") { _, _ -> shareBackup(uri) }
            .setNegativeButton("ĐÓNG", null)
            .show()
    }

    private fun shareBackup(uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Gửi file backup"))
    }

    private fun openImportPickerFromDownloads() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        importFromDownloadsLauncher.launch(intent)
    }

    private fun confirmImportBackup(uri: Uri) {
        lifecycleScope.launch {
            val hasData = withContext(Dispatchers.IO) {
                BackupManager.hasAnyBusinessData(this@ExportHistoryActivity)
            }

            if (hasData) {
                Toast.makeText(
                    this@ExportHistoryActivity,
                    "Chỉ cho import khi chưa có dữ liệu. Vui lòng xóa dữ liệu hiện tại trước.",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            val dialog = AlertDialog.Builder(this@ExportHistoryActivity)
                .setTitle("Import dữ liệu")
                .setMessage("Hệ thống đang trống dữ liệu. Bạn muốn khôi phục từ file backup này?")
                .setPositiveButton("IMPORT") { _, _ ->
                    performImportBackup(uri, overwrite = true)
                }
                .setNegativeButton("HỦY", null)
                .create()
            dialog.show()
        }
    }

    private fun performImportBackup(uri: Uri, overwrite: Boolean) {
        lifecycleScope.launch {
            try {
                val stats = withContext(Dispatchers.IO) {
                    BackupManager.importFromUri(this@ExportHistoryActivity, uri, overwrite)
                }
                Toast.makeText(
                    this@ExportHistoryActivity,
                    "Import xong: ${stats.tripCount} chuyến, ${stats.additionalExpenseCount} chi phí phát sinh",
                    Toast.LENGTH_LONG
                ).show()
                if (currentMonthFolder != null) {
                    loadFilesInCurrentMonth()
                } else {
                    loadMonthFolders()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ExportHistoryActivity, "Import lỗi: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    class MonthViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvMonthName: TextView = view.findViewById(R.id.tvMonthFolderName)
        val tvMonthMeta: TextView = view.findViewById(R.id.tvMonthFolderMeta)
    }

    inner class MonthAdapter(
        private val monthFolders: List<File>,
        private val onOpenMonth: (File) -> Unit
    ) : RecyclerView.Adapter<MonthViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MonthViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_export_month, parent, false)
            return MonthViewHolder(view)
        }

        override fun onBindViewHolder(holder: MonthViewHolder, position: Int) {
            val folder = monthFolders[position]
            val monthNumber = folder.name.removePrefix("thang_").toIntOrNull()
            val title = monthNumber
                ?.takeIf { it in 1..12 }
                ?.let { String.format(Locale.getDefault(), "Tháng %02d", it) }
                ?: folder.name

            val fileCount = listReportFilesRecursive(folder).size
            holder.tvMonthName.text = title
            holder.tvMonthMeta.text = "$fileCount file"
            holder.itemView.setOnClickListener { onOpenMonth(folder) }
        }

        override fun getItemCount() = monthFolders.size
    }

    class HistoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvFileName)
        val tvDate: TextView = view.findViewById(R.id.tvFileDate)
        val btnShare: ImageView = view.findViewById(R.id.btnShareFile)
        val btnDelete: ImageView = view.findViewById(R.id.btnDeleteFile)
    }

    inner class HistoryAdapter(
        private val rootDirectory: File?,
        private val files: List<File>,
        private val onShare: (File) -> Unit,
        private val onDelete: (File) -> Unit,
        private val onOpen: (File) -> Unit,
        private val onSelectToggle: (File) -> Unit
    ) : RecyclerView.Adapter<HistoryViewHolder>() {

        private var isSelectionMode: Boolean = false
        private var selectedSet: Set<File> = emptySet()

        fun setSelectionMode(enabled: Boolean) {
            isSelectionMode = enabled
            notifyDataSetChanged()
        }

        fun setSelectedFiles(selectedFiles: Set<File>) {
            selectedSet = selectedFiles
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_export_file, parent, false)
            return HistoryViewHolder(view)
        }

        override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
            val file = files[position]
            val displayPath = rootDirectory
                ?.let { root ->
                    file.absolutePath
                        .removePrefix(root.absolutePath)
                        .trimStart(File.separatorChar)
                        .replace(File.separatorChar, '/')
                }
                ?: file.name
            holder.tvName.text = displayPath
            
            val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            holder.tvDate.text = "Xuất lúc: ${sdf.format(Date(file.lastModified()))}"

            val isSelected = selectedSet.contains(file)
            (holder.itemView as? MaterialCardView)?.apply {
                strokeWidth = if (isSelected) 2 else 0
                strokeColor = getColor(R.color.primary_gold)
                alpha = if (isSelected) 0.92f else 1f
            }

            holder.btnShare.visibility = if (isSelectionMode) View.GONE else View.VISIBLE
            holder.btnDelete.visibility = if (isSelectionMode) View.GONE else View.VISIBLE

            holder.btnShare.setOnClickListener { onShare(file) }
            holder.btnDelete.setOnClickListener { onDelete(file) }

            holder.itemView.setOnClickListener {
                if (isSelectionMode) {
                    onSelectToggle(file)
                } else {
                    onOpen(file)
                }
            }

            holder.itemView.setOnLongClickListener {
                if (!isSelectionMode) {
                    selectionMode = true
                    updateSelectionUiState()
                    setSelectionMode(true)
                }
                onSelectToggle(file)
                true
            }
        }

        override fun getItemCount() = files.size
    }
}