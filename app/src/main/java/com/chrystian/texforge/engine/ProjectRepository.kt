package com.chrystian.texforge.engine

import android.content.Context
import java.io.File

data class TexTemplate(val title: String, val code: String)

object ProjectRepository {

    val templates = listOf(
        TexTemplate(
            title = "Clean Resume (Jake-Style)",
            code = """
\documentclass[letterpaper,11pt]{article}
\usepackage[empty]{fullpage}
\usepackage{titlesec}
\usepackage[hidelinks]{hyperref}
\usepackage{enumitem}
\raggedbottom
\raggedright
\setlength{\tabcolsep}{0in}

\titleformat{\section}{\vspace{-4pt}\scshape\raggedright\large}{}{0em}{}[\titlerule \vspace{-5pt}]

\begin{document}

\begin{center}
    \textbf{\Huge \scshape Your Name} \\ \vspace{2pt}
    \small +55 (31) 99999-9999 $|$ \href{mailto:email@example.com}{email@example.com} $|$
    \href{https://github.com/username}{github.com/username}
\end{center}

\section{Experience}
\begin{itemize}[leftmargin=0.15in, label={}]
    \item \textbf{Software Engineer} \hfill \textit{2025 -- Present} \\
    \textit{Company Name} \hfill \textit{Remote}
    \begin{itemize}
        \item Built high-throughput microservices and distributed event pipelines.
        \item Reduced tail latency and automated deployment workflows.
    \end{itemize}
\end{itemize}

\section{Education}
\begin{itemize}[leftmargin=0.15in, label={}]
    \item \textbf{B.S. in Information Systems} \hfill \textit{Expected Dec 2026} \\
    \textit{Universidade Federal de Minas Gerais (UFMG)}
\end{itemize}

\section{Technical Skills}
\begin{itemize}[leftmargin=0.15in, label={}]
    \item \textbf{Languages:} Java, Python, Kotlin, C/C++, Elixir, SQL
    \item \textbf{Infrastructure:} AWS, Kubernetes, Docker, Apache Kafka, PostgreSQL
\end{itemize}

\end{document}
            """.trimIndent()
        ),
        TexTemplate(
            title = "Academic Article",
            code = """
\documentclass[12pt,a4paper]{article}
\usepackage[utf8]{inputenc}
\usepackage{amsmath,amssymb}
\usepackage{geometry}
\geometry{margin=2.5cm}

\title{Technical Report Title}
\author{Author Name}
\date{\today}

\begin{document}
\maketitle

\begin{abstract}
Concise summary of the methodology, system architecture, and experimental evaluation.
\end{abstract}

\section{Introduction}
Write your introduction here. Inline math works seamlessly: ${'$'}O(n \log n)$ and $\sum_{i=1}^{n} x_i$.

\section{Methodology}
\begin{equation}
    f(x) = \int_{-\infty}^{\infty} \hat{f}(\xi) e^{2 \pi i \xi x} \, d\xi
\end{equation}

\end{document}
            """.trimIndent()
        )
    )

    private fun getProjectsDir(context: Context): File {
        return File(context.filesDir, "projects").apply { if (!exists()) mkdirs() }
    }

    fun listProjects(context: Context): List<File> {
        val dir = getProjectsDir(context)
        val files = dir.listFiles { f -> f.extension == "tex" }?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (files.isEmpty()) {
            val defaultFile = File(dir, "main.tex")
            defaultFile.writeText(templates.first().code)
            return listOf(defaultFile)
        }
        return files
    }

    fun saveProject(context: Context, fileName: String, content: String): File {
        val safeName = if (fileName.endsWith(".tex")) fileName else "$fileName.tex"
        val file = File(getProjectsDir(context), safeName)
        file.writeText(content)
        return file
    }

    fun deleteProject(file: File) {
        if (file.exists()) file.delete()
    }
}
