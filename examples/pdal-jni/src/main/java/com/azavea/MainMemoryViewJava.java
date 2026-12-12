package com.azavea;

import io.pdal.*;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;

class MainMemoryViewJava {
  // in-memory inputs are attached to the root stage, so the pipeline should not contain readers
  static String json = "{\"pipeline\":[{\"type\":\"filters.range\",\"limits\":\"X[2.5:4.5]\"},{\"type\":\"filters.reprojection\",\"in_srs\":\"EPSG:4326\",\"out_srs\":\"EPSG:3857\"}]}";
  static String jsonLas = "{\"pipeline\":[{\"filename\":\"data/1.2-with-color.las\",\"spatialreference\":\"EPSG:2993\"}]}";
  static String jsonReprojection = "{\"pipeline\":[{\"type\":\"filters.reprojection\",\"in_srs\":\"EPSG:2993\",\"out_srs\":\"EPSG:3857\"}]}";

  public static void main(String[] args) {
    // 1. points packed into a direct ByteBuffer are passed into PDAL with no copy
    double[][] points = {{1.0, 6.0, 1.5}, {2.0, 7.0, 3.5}, {3.0, 8.0, 5.5}, {4.0, 9.0, 7.5}, {5.0, 10.0, 9.5}};

    var dimTypes = new HashMap<String, SizedDimType>();
    dimTypes.put("X", new SizedDimType(DimType.X(), Double.BYTES, 0));
    dimTypes.put("Y", new SizedDimType(DimType.Y(), Double.BYTES, Double.BYTES));
    dimTypes.put("Z", new SizedDimType(DimType.Z(), Double.BYTES, 2 * Double.BYTES));

    var buffer = ByteBuffer.allocateDirect(points.length * 3 * Double.BYTES).order(ByteOrder.nativeOrder());
    for (double[] p : points) buffer.putDouble(p[0]).putDouble(p[1]).putDouble(p[2]);
    ((Buffer) buffer).flip();

    var pipeline = new Pipeline(json, new PointBuffer[] { new PointBuffer(buffer, dimTypes) }, LogLevel.Error());
    pipeline.execute();
    var pvs = pipeline.getPointViews();
    var pv = pvs.next();
    for (int i = 0; i < pv.length(); i++)
      System.out.println("PointBuffer point " + i + ": (" + pv.getX(i) + ", " + pv.getY(i) + ", " + pv.getZ(i) + ")");
    pv.close();
    pvs.close();
    pipeline.close();

    // 2. PointCloud read by one pipeline is passed into another one (copied into a direct buffer first)
    var pipelineLas = new Pipeline(jsonLas, LogLevel.Error());
    pipelineLas.execute();
    var pvsLas = pipelineLas.getPointViews();
    var pvLas = pvsLas.next();
    var pointCloud = pvLas.getPointCloud();
    pvLas.close();
    pvsLas.close();
    pipelineLas.close();

    var pipelineReprojection = new Pipeline(jsonReprojection, new PointBuffer[] { PointBuffer.apply(pointCloud) }, LogLevel.Error());
    pipelineReprojection.execute();
    var pvsReprojection = pipelineReprojection.getPointViews();
    var pvReprojection = pvsReprojection.next();
    System.out.println("PointCloud points: " + pvReprojection.length());
    System.out.println("PointCloud point 0: (" + pvReprojection.getX(0) + ", " + pvReprojection.getY(0) + ", " + pvReprojection.getZ(0) + ")");
    pvReprojection.close();
    pvsReprojection.close();
    pipelineReprojection.close();
  }
}
