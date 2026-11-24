package com.chrystian.texforge

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.chrystian.texforge.engine.LatexCompiler
import com.chrystian.texforge.engine.ProjectRepository
import kotlinx.coroutines.launch
import java.io.File

private val BgDark = Color(0xFF0A0E17)
private val SurfaceDark = Color(0xFF111827)
private val ElevatedDark = Color(0xFF1E293B)
private val BorderDark = Color(0xFF334155)
private val AccentEmerald = Color(0xFF10B981)
private val AccentBlue = Color(0xFF38BDF8)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentRed = Color(0xFFF43F5E)
private val TextLight = Color(0xFFF8FAFC)
private val TextMuted = Color(0xFF94A3B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                TexForgeApp()
            }
        }
    }
}

@Composable
fun TexForgeApp() {
    val context = LocalContext.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            LatexCompiler.init(context)
        } catch (e: Throwable) {
            LatexCompiler.hasError.value = true
            LatexCompiler.lastLog.value = "Init error: ${e.message}"
        }
    }

    var projects by remember { mutableStateOf(ProjectRepository.listProjects(context)) }
    var currentFile by remember { mutableStateOf(projects.first()) }
    var editorValue by remember {
        mutableStateOf(TextFieldValue(currentFile.readText()))
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var compiledPdf by remember { mutableStateOf<File?>(null) }
    var showNewFileDialog by remember { mutableStateOf(false) }

    fun saveCurrent() {
        ProjectRepository.saveProject(context, currentFile.name, editorValue.text)
    }

    fun triggerCompile() {
        saveCurrent()
        LatexCompiler.compile(editorValue.text) { pdfFile ->
            compiledPdf = pdfFile
            selectedTab = 1
            Toast.makeText(context, "PDF Compiled!", Toast.LENGTH_SHORT).show()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = SurfaceDark,
                modifier = Modifier.width(280.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TexForge Files", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextLight)
                        IconButton(onClick = { showNewFileDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "New File", tint = AccentEmerald)
                        }
                    }

                    HorizontalDivider(color = BorderDark)

                    projects.forEach { file ->
                        val isSelected = file.name == currentFile.name
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) AccentEmerald.copy(alpha = 0.16f) else ElevatedDark)
                                .border(
                                    1.dp,
                                    if (isSelected) AccentEmerald else BorderDark,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    saveCurrent()
                                    currentFile = file
                                    editorValue = TextFieldValue(file.readText())
                                    scope.launch { drawerState.close() }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(file.name, color = TextLight, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                            if (projects.size > 1) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete",
                                    tint = AccentRed,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            ProjectRepository.deleteProject(file)
                                            projects = ProjectRepository.listProjects(context)
                                            if (currentFile.name == file.name) {
                                                currentFile = projects.first()
                                                editorValue = TextFieldValue(currentFile.readText())
                                            }
                                        }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Templates", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextMuted)

                    ProjectRepository.templates.forEach { tpl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedDark)
                                .clickable {
                                    editorValue = TextFieldValue(tpl.code)
                                    saveCurrent()
                                    scope.launch { drawerState.close() }
                                    Toast.makeText(context, "Loaded ${tpl.title}", Toast.LENGTH_SHORT).show()
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tpl.title, color = TextLight, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    ) {
        Scaffold(
            containerColor = BgDark,
            topBar = {
                Surface(color = SurfaceDark) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "Files", tint = TextLight)
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = currentFile.name,
                                    color = TextLight,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (compiledPdf != null && compiledPdf!!.exists()) {
                                    IconButton(
                                        onClick = { sharePdfFile(context, compiledPdf!!, currentFile.nameWithoutExtension) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ElevatedDark)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Export PDF", tint = AccentBlue, modifier = Modifier.size(18.dp))
                                    }
                                }

                                Button(
                                    onClick = { triggerCompile() },
                                    enabled = !LatexCompiler.isCompiling.value,
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    if (LatexCompiler.isCompiling.value) {
                                        CircularProgressIndicator(
                                            color = BgDark,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = BgDark, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Compile", color = BgDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ModeTabChip("Code", selectedTab == 0, AccentBlue) { selectedTab = 0 }
                            ModeTabChip("PDF View", selectedTab == 1, AccentEmerald) { selectedTab = 1 }
                            ModeTabChip(
                                label = if (LatexCompiler.hasError.value) "Log (!)" else "Log",
                                selected = selectedTab == 2,
                                accent = if (LatexCompiler.hasError.value) AccentRed else AccentAmber
                            ) { selectedTab = 2 }
                        }
                        HorizontalDivider(color = BorderDark)
                    }
                }
            },
            bottomBar = {
                if (selectedTab == 0) {
                    LatexQuickToolbar(
                        onCopyAll = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("LaTeX", editorValue.text))
                            Toast.makeText(context, "Copied entire .tex code!", Toast.LENGTH_SHORT).show()
                        },
                        onPasteReplace = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val pasted = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                            if (!pasted.isNullOrEmpty()) {
                                editorValue = TextFieldValue(pasted, selection = TextRange(pasted.length))
                                saveCurrent()
                                Toast.makeText(context, "Replaced with clipboard!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onInsertSnippet = { snippet, cursorOffset ->
                            val text = editorValue.text
                            val start = editorValue.selection.start.coerceIn(0, text.length)
                            val end = editorValue.selection.end.coerceIn(0, text.length)
                            val newText = text.replaceRange(start, end, snippet)
                            val newCursor = (start + cursorOffset).coerceIn(0, newText.length)
                            editorValue = TextFieldValue(newText, selection = TextRange(newCursor))
                        }
                    )
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                when (selectedTab) {
                    0 -> LatexCodeEditor(
                        value = editorValue,
                        onValueChange = { editorValue = it }
                    )
                    1 -> NativePdfViewer(pdfFile = compiledPdf, onCompileNow = { triggerCompile() })
                    2 -> CompilerLogView(
                        log = LatexCompiler.lastLog.value,
                        hasError = LatexCompiler.hasError.value,
                        onCopyLog = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("LaTeX Log", LatexCompiler.lastLog.value))
                            Toast.makeText(context, "Log copied!", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    if (showNewFileDialog) {
        var newFileName by remember { mutableStateOf("document.tex") }
        AlertDialog(
            containerColor = ElevatedDark,
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("New .tex File", color = TextLight, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    singleLine = true,
                    label = { Text("Filename") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val created = ProjectRepository.saveProject(context, newFileName, ProjectRepository.templates.last().code)
                        projects = ProjectRepository.listProjects(context)
                        currentFile = created
                        editorValue = TextFieldValue(created.readText())
                        showNewFileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald)
                ) {
                    Text("Create", color = BgDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}

@Composable
fun ModeTabChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.18f) else ElevatedDark)
            .border(1.dp, if (selected) accent else BorderDark, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else TextMuted
        )
    }
}

@Composable
fun LatexCodeEditor(value: TextFieldValue, onValueChange: (TextFieldValue) -> Unit) {
    val scrollState = rememberScrollState()
    val lines = remember(value.text) { value.text.count { it == '\n' } + 1 }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .verticalScroll(scrollState)
            .padding(vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .width(38.dp)
                .padding(end = 6.dp),
            horizontalAlignment = Alignment.End
        ) {
            for (i in 1..lines) {
                Text(
                    text = "$i",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = TextMuted.copy(alpha = 0.5f)
                )
            }
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = TextLight
            ),
            cursorBrush = SolidColor(AccentEmerald),
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
    }
}

@Composable
fun LatexQuickToolbar(
    onCopyAll: () -> Unit,
    onPasteReplace: () -> Unit,
    onInsertSnippet: (String, Int) -> Unit
) {
    val symbols = listOf(
        "\\" to ("\\" to 1),
        "{}" to ("{}" to 1),
        "$" to ("$$" to 1),
        "\\section" to ("\\section{}" to 9),
        "\\textbf" to ("\\textbf{}" to 8),
        "\\item" to ("\\item " to 6),
        "\\begin" to ("\\begin{}\n\n\\end{}" to 7),
        "\\\\" to ("\\\\\n" to 3),
        "%" to ("%" to 1)
    )

    Surface(color = SurfaceDark, tonalElevation = 4.dp) {
        Column(modifier = Modifier.imePadding().navigationBarsPadding()) {
            HorizontalDivider(color = BorderDark)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToolbarChip(label = "Copy All", bg = AccentBlue.copy(alpha = 0.2f), fg = AccentBlue, onClick = onCopyAll)
                ToolbarChip(label = "Paste All", bg = AccentEmerald.copy(alpha = 0.2f), fg = AccentEmerald, onClick = onPasteReplace)

                symbols.forEach { (label, pair) ->
                    ToolbarChip(
                        label = label,
                        bg = ElevatedDark,
                        fg = TextLight,
                        onClick = { onInsertSnippet(pair.first, pair.second) }
                    )
                }
            }
        }
    }
}

@Composable
fun ToolbarChip(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

@Composable
fun NativePdfViewer(pdfFile: File?, onCompileNow: () -> Unit) {
    if (pdfFile == null || !pdfFile.exists()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = TextMuted, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("No PDF generated yet", color = TextMuted, fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onCompileNow,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald)
                ) {
                    Text("Compile Now", color = BgDark, fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    val bitmaps = remember(pdfFile, pdfFile.lastModified()) {
        val list = mutableListOf<Bitmap>()
        try {
            val fd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(fd)
            for (i in 0 until renderer.pageCount) {
                val page = renderer.openPage(i)
                val scale = 2.5f
                val bmp = Bitmap.createBitmap(
                    (page.width * scale).toInt(),
                    (page.height * scale).toInt(),
                    Bitmap.Config.ARGB_8888
                )
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.PageRenderMode.MODE_RENDER_PRINT)
                page.close()
                list.add(bmp)
            }
            renderer.close()
            fd.close()
        } catch (_: Exception) {
        }
        list
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E2430)),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(bitmaps) { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF Page",
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
            )
        }
    }
}

@Composable
fun CompilerLogView(log: String, hasError: Boolean, onCopyLog: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (hasError) "Compilation Failed" else "Compiler Output",
                color = if (hasError) AccentRed else AccentEmerald,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            TextButton(onClick = onCopyLog) {
                Text("Copy Log", color = AccentBlue)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceDark)
                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(
                text = log,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = TextLight
            )
        }
    }
}

private fun sharePdfFile(context: Context, pdfFile: File, baseName: String) {
    try {
        val exportFile = File(context.cacheDir, "$baseName.pdf")
        pdfFile.copyTo(exportFile, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export PDF"))
    } catch (e: Exception) {
        Toast.makeText(context, "Error sharing PDF: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
