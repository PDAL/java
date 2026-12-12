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

class MemoryViewSpec extends TestEnvironmentSpec {
  val rangeJson: String =
    """
      |{
      |  "pipeline": [
      |    {
      |      "type": "filters.range",
      |      "limits": "X[2.5:4.5]"
      |    }
      |  ]
      |}
     """.stripMargin

  val sortJson: String =
    """
      |{
      |  "pipeline": [
      |    {
      |      "type": "filters.sort",
      |      "dimension": "X"
      |    }
      |  ]
      |}
     """.stripMargin

  val mergeJson: String =
    """
      |{
      |  "pipeline": [
      |    {
      |      "type": "filters.merge"
      |    }
      |  ]
      |}
     """.stripMargin

  val mergeSortJson: String =
    """
      |{
      |  "pipeline": [
      |    {
      |      "type": "filters.merge"
      |    },
      |    {
      |      "type": "filters.sort",
      |      "dimension": "X"
      |    }
      |  ]
      |}
     """.stripMargin

  val xyzDimTypes: util.Map[String, SizedDimType] = {
    val m = new util.HashMap[String, SizedDimType]()
    m.put("X", SizedDimType(DimType.X, java.lang.Double.BYTES, 0))
    m.put("Y", SizedDimType(DimType.Y, java.lang.Double.BYTES, java.lang.Double.BYTES))
    m.put("Z", SizedDimType(DimType.Z, java.lang.Double.BYTES, 2 * java.lang.Double.BYTES))
    m
  }

  def xyzBuffer(points: Seq[(Double, Double, Double)]): ByteBuffer = {
    val buffer = ByteBuffer.allocateDirect(points.length * 3 * java.lang.Double.BYTES).order(ByteOrder.nativeOrder())
    points.foreach { case (x, y, z) => buffer.putDouble(x).putDouble(y).putDouble(z) }
    (buffer: Buffer).flip()
    buffer
  }

  val xyzPoints: Seq[(Double, Double, Double)] =
    Seq((1.0, 6.0, 1.5), (2.0, 7.0, 3.5), (3.0, 8.0, 5.5), (4.0, 9.0, 7.5), (5.0, 10.0, 9.5))

  def readXYZ(p: Pipeline): Seq[(Double, Double, Double)] = {
    val pvi = p.getPointViews()
    val pv = pvi.next()
    val result = (0 until pv.length()).map(i => (pv.getX(i), pv.getY(i), pv.getZ(i)))
    pv.close()
    pvi.close()
    result
  }

  describe("PointBuffer") {
    it("should compute point size and length") {
      val pb = PointBuffer(xyzBuffer(xyzPoints), xyzDimTypes)
      pb.pointSize should be(24)
      pb.length should be(5)
    }

    it("should not accept a heap ByteBuffer") {
      val buffer = ByteBuffer.allocate(24).order(ByteOrder.nativeOrder())
      intercept[IllegalArgumentException](PointBuffer(buffer, xyzDimTypes))
    }

    it("should not accept a ByteBuffer in a non native byte order") {
      val order = if (ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
      intercept[IllegalArgumentException](PointBuffer(ByteBuffer.allocateDirect(24).order(order), xyzDimTypes))
    }

    it("should not accept a ByteBuffer which size is not a multiple of the point size") {
      val buffer = ByteBuffer.allocateDirect(25).order(ByteOrder.nativeOrder())
      intercept[IllegalArgumentException](PointBuffer(buffer, xyzDimTypes))
    }
  }

  describe("Pipeline with PointBuffer inputs") {
    it("should read and filter a PointBuffer") {
      val p = Pipeline(rangeJson, inputs = Seq(PointBuffer(xyzBuffer(xyzPoints), xyzDimTypes)))
      p.execute()
      readXYZ(p) should be(Seq((3.0, 8.0, 5.5), (4.0, 9.0, 7.5)))
      p.close()
    }

    it("should read a PointBuffer starting from the buffer position") {
      val buffer = xyzBuffer(xyzPoints)
      (buffer: Buffer).position(3 * 3 * java.lang.Double.BYTES)
      val p = Pipeline(sortJson, Seq(PointBuffer(buffer, xyzDimTypes)))
      p.execute()
      readXYZ(p) should be(xyzPoints.drop(3))
      p.close()
    }

    it("should read multiple PointBuffers as separate point views") {
      val (left, right) = xyzPoints.splitAt(2)
      val p = Pipeline(
        sortJson,
        Seq(PointBuffer(xyzBuffer(right), xyzDimTypes), PointBuffer(xyzBuffer(left), xyzDimTypes))
      )
      p.execute()
      val pvi = p.getPointViews()
      pvi.asScala
        .map { pv =>
          val length = pv.length(); pv.close(); length
        }
        .toList
        .sorted should be(List(2, 3))
      pvi.close()
      p.close()
    }

    it("should read and merge multiple PointBuffers") {
      val (left, right) = xyzPoints.splitAt(2)
      val p = Pipeline(
        mergeSortJson,
        Seq(PointBuffer(xyzBuffer(right), xyzDimTypes), PointBuffer(xyzBuffer(left), xyzDimTypes))
      )
      p.execute()
      readXYZ(p) should be(xyzPoints)
      p.close()
    }

    it("should execute the same pipeline twice") {
      val p = Pipeline(rangeJson, Seq(PointBuffer(xyzBuffer(xyzPoints), xyzDimTypes)))
      p.execute()
      p.execute()
      readXYZ(p) should be(Seq((3.0, 8.0, 5.5), (4.0, 9.0, 7.5)))
      p.close()
    }

    it("should throw InitializationException when the pipeline json contains a reader") {
      intercept[InitializationException](Pipeline(json, Seq(PointBuffer(xyzBuffer(xyzPoints), xyzDimTypes))))
    }

    it("should throw InitializationException when inputs contain nulls") {
      intercept[InitializationException](Pipeline(rangeJson, Seq(null: PointBuffer))).getMessage should include(
        "should not contain nulls"
      )
    }

    it("should throw InitializationException when dim type is not supported") {
      val dimTypes = new util.HashMap[String, SizedDimType](xyzDimTypes)
      dimTypes.put("Z",
                   SizedDimType(DimType(DimType.Id.Z, "unknown"), java.lang.Double.BYTES, 2 * java.lang.Double.BYTES)
      )
      intercept[InitializationException](Pipeline(rangeJson, Seq(PointBuffer(xyzBuffer(xyzPoints), dimTypes))))
    }

    it("should throw ExecutionException when dims do not contain all of X, Y and Z") {
      val dimTypes = new util.HashMap[String, SizedDimType](xyzDimTypes)
      dimTypes.remove("Z")
      dimTypes.put("Elevation",
                   SizedDimType(DimType("Elevation", "double"), java.lang.Double.BYTES, 2 * java.lang.Double.BYTES)
      )
      val p = Pipeline(rangeJson, Seq(PointBuffer(xyzBuffer(xyzPoints), dimTypes)))
      intercept[ExecutionException](p.execute()).getMessage should include("all or none of X, Y and Z")
      p.close()
    }
  }

  describe("Pipeline with PointCloud inputs") {
    it("should read a PointCloud read by another pipeline") {
      pipeline.execute()
      val pvi = pipeline.getPointViews()
      val pv = pvi.next()
      val layout = pv.layout()
      val pc = pv.getPointCloud(layout.dimTypes())

      val p = Pipeline(mergeJson, inputs = Seq(pc))
      p.execute()
      val pviMemory = p.getPointViews()
      val pvMemory = pviMemory.next()

      pvMemory.length() should be(pv.length())
      pvMemory.getX(0) should be(pv.getX(0))
      pvMemory.getY(0) should be(pv.getY(0))
      pvMemory.getZ(0) should be(pv.getZ(0))
      pvMemory.getShort(0, "Intensity") should be(pv.getShort(0, "Intensity"))
      pvMemory.getByte(0, "Classification") should be(pv.getByte(0, "Classification"))
      pvMemory.getShort(0, "Red") should be(pv.getShort(0, "Red"))

      pvMemory.close()
      pviMemory.close()
      p.close()
      layout.close()
      pv.close()
      pvi.close()
    }
  }
}
