/**
 * **************************************************************************** Copyright (c) 2016, hobu Inc.
 * (info@hobu.co)
 *
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted provided that the
 * following conditions are met:
 *
 * * Redistributions of source code must retain the above copyright notice, this list of conditions and the following
 * disclaimer. * Redistributions in binary form must reproduce the above copyright notice, this list of conditions and
 * the following disclaimer in the documentation and/or other materials provided with the distribution. * Neither the
 * name of Hobu, Inc. nor the names of its contributors may be used to endorse or promote products derived from this
 * software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
 * INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package io.pdal

import java.nio.file.{Files, Path}
import java.util.Locale

import scala.sys.process.Process

/**
 * A drop-in replacement for `com.github.sbt.jni.syntax.NativeLoader` that also works on Windows.
 *
 * sbt-jni resolves the platform of a packaged library with `uname -sm`, which is not available on Windows
 * (https://github.com/sbt/sbt-jni/issues/20). On Windows the platform is derived from the JVM system properties
 * instead; everywhere else the sbt-jni behaviour is kept, so the resource layout of the published jars is unchanged.
 */
class NativeLoader(nativeLibrary: String) {
  NativeLoader.load(nativeLibrary)
}

object NativeLoader {
  def isWindows: Boolean = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")

  /**
   * The `<arch>-<kernel>` platform; it must match `nativePlatform` of the native sbt project.
   */
  lazy val platform: String = if (isWindows) windowsPlatform else unamePlatform

  private def windowsPlatform: String = {
    val arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT) match {
      case "amd64" | "x86_64"  => "x86_64"
      case "aarch64" | "arm64" => "aarch64"
      case other               => other
    }
    s"$arch-windows"
  }

  private def unamePlatform: String = {
    val line =
      try Process("uname -sm").!!.linesIterator.next()
      catch { case _: Exception => throw new UnsatisfiedLinkError("Error running `uname` command") }

    line.split(" ") match {
      case Array(kernel, arch) =>
        s"${arch.toLowerCase(Locale.ROOT).replaceAll("\\s", "")}-${kernel.toLowerCase(Locale.ROOT).replaceAll("\\s", "")}"
      case _ =>
        throw new UnsatisfiedLinkError(s"Could not determine platform: 'uname -sm' returned unexpected string: $line")
    }
  }

  def load(nativeLibrary: String): Unit =
    try System.loadLibrary(nativeLibrary)
    catch { case _: UnsatisfiedLinkError => loadPackaged(nativeLibrary) }

  private def loadPackaged(nativeLibrary: String): Unit = {
    val lib: String = System.mapLibraryName(nativeLibrary)
    val resourcePath: String = s"/native/$platform/$lib"
    val resourceStream = Option(getClass.getResourceAsStream(resourcePath)).getOrElse {
      throw new UnsatisfiedLinkError(s"Native library $lib ($resourcePath) cannot be found on the classpath.")
    }

    val extractedPath: Path = Files.createTempDirectory("jni-").resolve(lib)
    try Files.copy(resourceStream, extractedPath)
    catch { case e: Exception => throw new UnsatisfiedLinkError(s"Error while extracting native library: $e") }
    finally resourceStream.close()

    System.load(extractedPath.toAbsolutePath.toString)
  }
}
