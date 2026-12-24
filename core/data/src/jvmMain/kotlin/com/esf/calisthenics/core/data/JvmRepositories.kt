package com.esf.calisthenics.core.data

import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File

// Android / JVM entry points: the app keeps passing its filesDir as a java.io.File.
fun FileAthleteRepository(directory: File) = FileAthleteRepository(FileSystem.SYSTEM, directory.toOkioPath())
fun FileRivalRepository(directory: File) = FileRivalRepository(FileSystem.SYSTEM, directory.toOkioPath())
fun FileGrowthRepository(directory: File) = FileGrowthRepository(FileSystem.SYSTEM, directory.toOkioPath())
fun FileSessionStore(directory: File) = FileSessionStore(FileSystem.SYSTEM, directory.toOkioPath())
fun FileDraftStore(directory: File) = FileDraftStore(FileSystem.SYSTEM, directory.toOkioPath())
