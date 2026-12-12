package com.azavea

import io.pdal._

import java.nio.{Buffer, ByteBuffer, ByteOrder}
import java.util

object MainMemoryView {
  // in-memory inputs are attached to the root stage, so the pipeline should not contain readers
  val json =
    """
      |{
      |  "pipeline":[
      |    {
      |      "type": "filters.range",
      |      "limits": "X[2.5:4.5]"
      |    },
      |    {
      |      "type": "filters.reprojection",
      |      "in_srs": "EPSG:4326",
      |      "out_srs": "EPSG:3857"
      |    }
      |  ]
      |}
    """.stripMargin

  val jsonLas =
    """
      |{
      |  "pipeline":[
      |    {
      |      "filename":"data/1.2-with-color.las",
      |      "spatialreference":"EPSG:2993"
      |    }
      |  ]
      |}
    """.stripMargin

  val jsonReprojection =
    """
      |{
      |  "pipeline":[
      |    {
      |      "type": "filters.reprojection",
      |      "in_srs": "EPSG:2993",
      |      "out_srs": "EPSG:3857"
      |    }
      |  ]
      |}
    """.stripMargin

  def main(args: Array[String]) = {
    // 1. points packed into a direct ByteBuffer are passed into PDAL with no copy
    val points = Seq((1.0, 6.0, 1.5), (2.0, 7.0, 3.5), (3.0, 8.0, 5.5), (4.0, 9.0, 7.5), (5.0, 10.0, 9.5))

    val dimTypes = new util.HashMap[String, SizedDimType]()
    dimTypes.put("X", SizedDimType(DimType.X, java.lang.Double.BYTES, 0))
    dimTypes.put("Y", SizedDimType(DimType.Y, java.lang.Double.BYTES, java.lang.Double.BYTES))
    dimTypes.put("Z", SizedDimType(DimType.Z, java.lang.Double.BYTES, 2 * java.lang.Double.BYTES))

    val buffer = ByteBuffer.allocateDirect(points.length * 3 * java.lang.Double.BYTES).order(ByteOrder.nativeOrder())
    points.foreach { case (x, y, z) => buffer.putDouble(x).putDouble(y).putDouble(z) }
    (buffer: Buffer).flip()

    val pipeline = Pipeline(json, inputs = Seq(PointBuffer(buffer, dimTypes)))
    pipeline.execute()
    val pvs = pipeline.getPointViews()
    val pv = pvs.next()
    (0 until pv.length()).foreach { i => println(s"PointBuffer point $i: (${pv.getX(i)}, ${pv.getY(i)}, ${pv.getZ(i)})") }
    pv.close()
    pvs.close()
    pipeline.close()

    // 2. PointCloud read by one pipeline is passed into another one (copied into a direct buffer first)
    val pipelineLas = Pipeline(jsonLas)
    pipelineLas.execute()
    val pvsLas = pipelineLas.getPointViews()
    val pvLas = pvsLas.next()
    val pointCloud = pvLas.getPointCloud()
    pvLas.close()
    pvsLas.close()
    pipelineLas.close()

    val pipelineReprojection = Pipeline(jsonReprojection, inputs = Seq(pointCloud))
    pipelineReprojection.execute()
    val pvsReprojection = pipelineReprojection.getPointViews()
    val pvReprojection = pvsReprojection.next()
    println(s"PointCloud points: ${pvReprojection.length()}")
    println(s"PointCloud point 0: (${pvReprojection.getX(0)}, ${pvReprojection.getY(0)}, ${pvReprojection.getZ(0)})")
    pvReprojection.close()
    pvsReprojection.close()
    pipelineReprojection.close()
  }
}
