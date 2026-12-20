package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.local.FolderEntity
import com.example.data.local.MaterialEntity
import com.example.data.model.FileFormat
import com.example.data.model.ProcessingStage
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ProcessingStageCard
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSecondary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MaterialsScreen(
    materials: List<MaterialEntity>,
    folders: List<FolderEntity>,
    formatBytes: (Long) -> String,
    createCameraFile: () -> File,
    openUploadOnLaunch: Boolean,
    onUploadConsumed: () -> Unit,
    onUploadMaterial: (
        uri: Uri,
        title: String,
        subject: String,
        chapter: String,
        topic: String,
        description: String,
        folderId: String?,
        overrideFormat: FileFormat?
    ) -> Unit,
    onCreateFolder: (name: String, colorHex: String) -> Unit,
    onRenameOrganize: (
        materialId: String,
        title: String,
        subject: String,
        chapter: String,
        topic: String,
        description: String,
        folderId: String?
    ) -> Unit,
    onRetryAnalysis: (String) -> Unit,
    onDeleteMaterial: (String) -> Unit,
    onQuickGenerateQuiz: (MaterialEntity) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedSubject by remember { mutableStateOf("All") }
    var showUploadSheet by remember { mutableStateOf(openUploadOnLaunch) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var selectedMaterial by remember { mutableStateOf<MaterialEntity?>(null) }
    var editingMaterial by remember { mutableStateOf<MaterialEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<MaterialEntity?>(null) }

    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingOverrideFormat by remember { mutableStateOf<FileFormat?>(null) }
    var cameraFileUri by remember { mutableStateOf<Uri?>(null) }

    if (openUploadOnLaunch && !showUploadSheet) {
        showUploadSheet = true
        onUploadConsumed()
    } else if (openUploadOnLaunch) {
        onUploadConsumed()
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingOverrideFormat = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingOverrideFormat = FileFormat.JPG
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && cameraFileUri != null) {
            pendingUri = cameraFileUri
            pendingOverrideFormat = FileFormat.JPG
        }
    }

    val launchCamera: () -> Unit = {
        val file = createCameraFile()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraFileUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            onNotify(context.getString(R.string.camera_permission_denied))
        }
    }

    val subjects = remember(materials, folders) {
        (listOf("All") + folders.map { it.name } + materials.map { it.subject }).distinct()
    }

    val filtered = remember(materials, searchQuery, selectedSubject) {
        materials.filter { mat ->
            val matchSubject = selectedSubject == "All" ||
                mat.subject.equals(selectedSubject, ignoreCase = true) ||
                folders.firstOrNull { it.id == mat.folderId }?.name.equals(selectedSubject, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val matchQuery = q.isBlank() ||
                mat.title.lowercase().contains(q) ||
                mat.subject.lowercase().contains(q) ||
                mat.chapter.lowercase().contains(q) ||
                mat.topic.lowercase().contains(q)
            matchSubject && matchQuery
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showUploadSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("upload_material_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Upload Study Material")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Study Materials", style = MaterialTheme.typography.headlineLarge)
                    IconButton(
                        onClick = { showFolderDialog = true },
                        modifier = Modifier.testTag("create_folder_button")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search title, subject, chapter or topic") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("materials_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subjects.forEach { subject ->
                        FilterChip(
                            selected = selectedSubject == subject,
                            onClick = { selectedSubject = subject },
                            label = { Text(subject) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateView(
                    title = if (materials.isEmpty()) "No study materials yet" else "No matching materials",
                    subtitle = if (materials.isEmpty())
                        "Upload PDFs, DOC/DOCX, TXT notes, screenshots, or snap a photo of handwritten pages."
                    else
                        "Try clearing your search filter or selecting All subjects.",
                    ctaLabel = "Upload Study Material",
                    onCtaClick = { showUploadSheet = true },
                    illustrationRes = R.drawable.img_empty_materials
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { mat ->
                        MaterialCard(
                            material = mat,
                            sizeLabel = formatBytes(mat.fileSizeBytes),
                            onClick = { selectedMaterial = mat },
                            onRetry = { onRetryAnalysis(mat.id) },
                            onGenerateQuiz = { onQuickGenerateQuiz(mat) }
                        )
                    }
                }
            }
        }
    }

    // Upload Bottom Sheet
    if (showUploadSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var title by remember { mutableStateOf("") }
        var subject by remember { mutableStateOf("") }
        var chapter by remember { mutableStateOf("") }
        var topic by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var selectedFolderId by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(
            onDismissRequest = {
                showUploadSheet = false
                pendingUri = null
            },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Upload Study Material", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Supported: PDF, DOC, DOCX, TXT, JPG, JPEG, PNG (max 25 MB).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            documentPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/plain",
                                    "image/*"
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_document_button")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Files", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_photo_button")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Gallery", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) launchCamera()
                            else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("take_photo_button")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Camera", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (pendingUri != null) {
                    Surface(
                        color = StatusSuccess.copy(alpha = 0.12f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (pendingOverrideFormat?.isImage == true) {
                                Image(
                                    painter = rememberAsyncImagePainter(pendingUri),
                                    contentDescription = "Selected file preview",
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = StatusSuccess)
                            }
                            Text(
                                text = "File ready for upload & Gemini analysis",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusSuccess,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Material Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject (e.g. Biology, Calculus)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = chapter,
                        onValueChange = { chapter = it },
                        label = { Text("Chapter") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text("Topic") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (folders.isNotEmpty()) {
                    Text("Assign to Folder", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        folders.forEach { folder ->
                            FilterChip(
                                selected = selectedFolderId == folder.id,
                                onClick = {
                                    selectedFolderId = if (selectedFolderId == folder.id) null else folder.id
                                    if (subject.isBlank()) subject = folder.name
                                },
                                label = { Text(folder.name) }
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        val uri = pendingUri ?: return@Button
                        onUploadMaterial(
                            uri, title, subject.ifBlank { "General Studies" },
                            chapter, topic, description, selectedFolderId, pendingOverrideFormat
                        )
                        pendingUri = null
                        showUploadSheet = false
                    },
                    enabled = pendingUri != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_upload_button")
                ) {
                    Text("Upload & Analyse with Gemini")
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Create Folder Dialog
    if (showFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("New Subject Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name (e.g. Organic Chemistry)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFolder(folderName, "#3157D5")
                        showFolderDialog = false
                    },
                    enabled = folderName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Material Detail Sheet
    selectedMaterial?.let { liveMat ->
        val latest = materials.firstOrNull { it.id == liveMat.id } ?: liveMat
        val stage = ProcessingStage.entries.firstOrNull { it.name == latest.processingStage }
            ?: ProcessingStage.COMPLETED
        val chapters = parseList(latest.chaptersJson)
        val topics = parseList(latest.topicsJson)
        val definitions = parseList(latest.keyDefinitionsJson)
        val formulas = parseList(latest.keyFormulasJson)
        val isImage = latest.fileFormat == "JPG" || latest.fileFormat == "PNG"

        ModalBottomSheet(
            onDismissRequest = { selectedMaterial = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(latest.title, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "${latest.subject} · ${latest.fileFormat} · ${formatBytes(latest.fileSizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        IconButton(onClick = { editingMaterial = latest }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit material")
                        }
                        IconButton(onClick = { deleteCandidate = latest }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete material", tint = StatusError)
                        }
                    }
                }

                if (isImage && latest.localFilePath.isNotBlank() && File(latest.localFilePath).exists()) {
                    Image(
                        painter = rememberAsyncImagePainter(File(latest.localFilePath)),
                        contentDescription = latest.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop
                    )
                }

                ProcessingStageCard(stage, latest.processingProgress, latest.errorMessage)

                if (stage == ProcessingStage.FAILED) {
                    OutlinedButton(
                        onClick = { onRetryAnalysis(latest.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry AI Analysis")
                    }
                }

                if (latest.summary.isNotBlank()) {
                    Text("AI Summary", style = MaterialTheme.typography.titleMedium)
                    Text(latest.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (chapters.isNotEmpty()) {
                    Text("Chapters Identified", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        chapters.forEach { ch ->
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                                Text(ch, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
                if (topics.isNotEmpty()) {
                    Text("Core Topics", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        topics.forEach { tp ->
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(50)) {
                                Text(tp, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
                if (definitions.isNotEmpty()) {
                    Text("Key Definitions", style = MaterialTheme.typography.titleSmall)
                    definitions.take(5).forEach { def ->
                        Text("• $def", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (formulas.isNotEmpty()) {
                    Text("Formulas & Rules", style = MaterialTheme.typography.titleSmall)
                    formulas.take(5).forEach { f ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(f, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                }

                if (stage == ProcessingStage.COMPLETED) {
                    Button(
                        onClick = {
                            selectedMaterial = null
                            onQuickGenerateQuiz(latest)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate Assessment from Material")
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Rename & Organize Dialog
    editingMaterial?.let { mat ->
        var title by remember { mutableStateOf(mat.title) }
        var subject by remember { mutableStateOf(mat.subject) }
        var chapter by remember { mutableStateOf(mat.chapter) }
        var topic by remember { mutableStateOf(mat.topic) }
        var description by remember { mutableStateOf(mat.description) }
        AlertDialog(
            onDismissRequest = { editingMaterial = null },
            title = { Text("Rename & Organize") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
                    OutlinedTextField(value = chapter, onValueChange = { chapter = it }, label = { Text("Chapter") }, singleLine = true)
                    OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Topic") }, singleLine = true)
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRenameOrganize(mat.id, title, subject, chapter, topic, description, mat.folderId)
                    editingMaterial = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingMaterial = null }) { Text("Cancel") }
            }
        )
    }

    // Delete confirmation
    deleteCandidate?.let { mat ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Material?") },
            text = { Text("Remove \"${mat.title}\" from your device and cloud account?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMaterial(mat.id)
                        deleteCandidate = null
                        selectedMaterial = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MaterialCard(
    material: MaterialEntity,
    sizeLabel: String,
    onClick: () -> Unit,
    onRetry: () -> Unit,
    onGenerateQuiz: () -> Unit
) {
    val stage = ProcessingStage.entries.firstOrNull { it.name == material.processingStage }
        ?: ProcessingStage.COMPLETED
    val dateFmt = SimpleDateFormat("MMM d", Locale.getDefault())
    val formatIcon = when (material.fileFormat) {
        "PDF" -> Icons.Rounded.PictureAsPdf
        "JPG", "PNG" -> Icons.Rounded.Image
        else -> Icons.Rounded.Description
    }
    val statusColor = when (stage) {
        ProcessingStage.COMPLETED -> StatusSuccess
        ProcessingStage.FAILED -> StatusError
        else -> StatusWarning
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BrandPrimary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(formatIcon, contentDescription = material.fileFormat, tint = BrandPrimary, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = material.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${material.subject} · ${material.fileFormat} · $sizeLabel · ${dateFmt.format(Date(material.uploadedAt))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (material.syncStatus == "SYNCED") Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                    contentDescription = material.syncStatus,
                    tint = if (material.syncStatus == "SYNCED") StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(50)) {
                    Text(
                        text = stage.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (stage == ProcessingStage.FAILED) {
                    TextButton(onClick = onRetry) {
                        Text("Retry")
                    }
                } else if (stage == ProcessingStage.COMPLETED) {
                    TextButton(onClick = onGenerateQuiz) {
                        Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Quiz")
                    }
                }
            }
        }
    }
}

private fun parseList(raw: String): List<String> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
}.getOrDefault(emptyList())
