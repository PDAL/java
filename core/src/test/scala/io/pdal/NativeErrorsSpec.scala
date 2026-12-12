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

/**
 * Native errors should become Java exceptions and never terminate the JVM.
 */
class NativeErrorsSpec extends TestEnvironmentSpec {
  describe("Pipeline native errors") {
    it("should throw ExecutionException when metadata is requested before execution") {
      val p = Pipeline(json)
      intercept[ExecutionException](p.getMetadata()).getMessage should include("has not been executed")
      p.close()
    }

    it("should throw ExecutionException when schema is requested before execution") {
      val p = Pipeline(json)
      intercept[ExecutionException](p.getSchema()).getMessage should include("has not been executed")
      p.close()
    }

    it("should throw ExecutionException when point views are requested before execution") {
      val p = Pipeline(json)
      intercept[ExecutionException](p.getPointViews()).getMessage should include("has not been executed")
      p.close()
    }

    it("should throw IllegalStateException when used after close") {
      val p = Pipeline(json)
      p.close()
      intercept[IllegalStateException](p.execute())
      intercept[IllegalStateException](p.getMetadata())
      intercept[IllegalStateException](p.getPipeline())
      intercept[IllegalStateException](p.getLogLevel())
    }

    it("should allow to close twice") {
      val p = Pipeline(json)
      p.close()
      p.close()
      p.ptr() should be(0)
    }
  }

  describe("PointView native errors") {
    it("should throw IllegalStateException when PointView is used after close") {
      val p = Pipeline(json)
      p.execute()
      val pvi = p.getPointViews()
      val pv = pvi.next()
      pv.close()
      intercept[IllegalStateException](pv.length())
      intercept[IllegalStateException](pv.getPackedPoints())
      pv.close()
      pvi.close()
      p.close()
    }

    it("should throw IllegalStateException when PointViewIterator is used after close") {
      val p = Pipeline(json)
      p.execute()
      val pvi = p.getPointViews()
      pvi.close()
      intercept[IllegalStateException](pvi.hasNext)
      intercept[IllegalStateException](pvi.next())
      pvi.close()
      p.close()
    }

    it("should throw NoSuchElementException when PointViewIterator is out of bounds") {
      val p = Pipeline(json)
      p.execute()
      val pvi = p.getPointViews()
      pvi.next().close()
      intercept[java.util.NoSuchElementException](pvi.next()).getMessage should include("out of bounds")
      pvi.close()
      p.close()
    }

    it("should throw ExecutionException when point index is out of bounds") {
      val p = Pipeline(json)
      p.execute()
      val pvi = p.getPointViews()
      val pv = pvi.next()
      intercept[ExecutionException](pv.getPackedPoint(-1)).getMessage should include("out of bounds")
      intercept[ExecutionException](pv.getPackedPoint(pv.length().toLong)).getMessage should include("out of bounds")
      intercept[ExecutionException](pv.getX(pv.length())).getMessage should include("out of bounds")
      pv.getPackedPoint(pv.length().toLong - 1).length.toLong should be(pv.layout().pointSize())
      pv.close()
      pvi.close()
      p.close()
    }

    it("should throw IllegalStateException when PointLayout is used after close") {
      val p = Pipeline(json)
      p.execute()
      val pvi = p.getPointViews()
      val pv = pvi.next()
      val layout = pv.layout()
      layout.close()
      intercept[IllegalStateException](layout.pointSize())
      layout.close()
      pv.close()
      pvi.close()
      p.close()
    }
  }

  describe("TriangularMesh native errors") {
    it("should throw ExecutionException when triangle index is out of bounds") {
      val p = Pipeline(jsonDelaunay)
      p.execute()
      val pvi = p.getPointViews()
      val pv = pvi.next()
      val mesh = pv.getTriangularMesh()
      intercept[ExecutionException](mesh.get(-1)).getMessage should include("out of bounds")
      intercept[ExecutionException](mesh.get(mesh.size().toLong)).getMessage should include("out of bounds")
      mesh.get(mesh.size().toLong - 1) should be(mesh.asArray().last)
      mesh.close()
      pv.close()
      pvi.close()
      p.close()
    }

    it("should throw NoSuchElementException when TriangularMesh iterator is out of bounds") {
      val p = Pipeline(jsonDelaunay)
      p.execute()
      val pvi = p.getPointViews()
      val pv = pvi.next()
      val mesh = pv.getTriangularMesh()
      while (mesh.hasNext) mesh.next()
      intercept[java.util.NoSuchElementException](mesh.next()).getMessage should include("out of bounds")
      mesh.close()
      pv.close()
      pvi.close()
      p.close()
    }

    it("should read TriangularMesh after its PointView is closed") {
      val p = Pipeline(jsonDelaunay)
      p.execute()
      val pvi = p.getPointViews()
      val pv = pvi.next()
      val mesh = pv.getTriangularMesh()
      pv.close()
      mesh.asArray().toList should be(expectedDelaunayPlyTriangles)
      mesh.close()
      pvi.close()
      p.close()
    }

    it("should throw IllegalStateException when TriangularMesh is used after close") {
      val p = Pipeline(jsonDelaunay)
      p.execute()
      val pvi = p.getPointViews()
      val pv = pvi.next()
      val mesh = pv.getTriangularMesh()
      mesh.close()
      intercept[IllegalStateException](mesh.asArray())
      mesh.close()
      pv.close()
      pvi.close()
      p.close()
    }
  }
}
