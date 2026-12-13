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

import java.nio.{Buffer, ByteBuffer, ByteOrder}
import java.util

import scala.collection.JavaConverters._

/**
 * PointBuffer abstraction to pass packed point(s) stored off-heap into the PDAL Pipeline (via readers.memoryview).
 * Points are read from the buffer position to its limit, the buffer should be direct and in the native byte order.
 * SizedDimType contains size and offset for a particular packed point with the current set of dims, dims should contain
 * all of X, Y and Z.
 */
case class PointBuffer(buffer: ByteBuffer, dimTypes: util.Map[String, SizedDimType]) {
  require(buffer.isDirect, "PointBuffer requires a direct ByteBuffer.")
  require(buffer.order() == ByteOrder.nativeOrder(), "PointBuffer requires a ByteBuffer in the native byte order.")

  private val dims: Array[(String, SizedDimType)] = dimTypes.asScala.toArray.sortBy(_._2.offset)
  val pointSize: Int = dimTypes.values.asScala.map(_.size).sum.toInt

  require(pointSize > 0, "PointBuffer requires at least one dim.")
  require(
    dims.forall { case (_, sdt) => sdt.offset >= 0 && sdt.offset + sdt.size <= pointSize },
    "PointBuffer dims should fit into the point size."
  )
  require(buffer.remaining() % pointSize == 0, "PointBuffer size should be a multiple of the point size.")

  val length: Int = buffer.remaining() / pointSize

  /**
   * JNI accessors.
   */
  private[pdal] def position(): Int = buffer.position()
  private[pdal] def dimNames(): Array[String] = dims.map(_._1)
  private[pdal] def dimTypeNames(): Array[String] = dims.map(_._2.dimType.`type`)
  private[pdal] def dimSizes(): Array[Long] = dims.map(_._2.size)
  private[pdal] def dimOffsets(): Array[Long] = dims.map(_._2.offset)
}

object PointBuffer {

  /**
   * Copies PointCloud packed points into a direct buffer.
   */
  def apply(pc: PointCloud): PointBuffer = {
    val buffer = ByteBuffer.allocateDirect(pc.bytes.length).order(ByteOrder.nativeOrder())
    buffer.put(pc.bytes)
    // Buffer upcast keeps the bytecode JDK 8 compatible
    (buffer: Buffer).flip()
    PointBuffer(buffer, pc.dimTypes)
  }
}
