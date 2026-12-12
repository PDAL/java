/******************************************************************************
* Copyright (c) 2016, hobu Inc.  (info@hobu.co)
*
* All rights reserved.
*
* Redistribution and use in source and binary forms, with or without
* modification, are permitted provided that the following
* conditions are met:
*
*     * Redistributions of source code must retain the above copyright
*       notice, this list of conditions and the following disclaimer.
*     * Redistributions in binary form must reproduce the above copyright
*       notice, this list of conditions and the following disclaimer in
*       the documentation and/or other materials provided
*       with the distribution.
*     * Neither the name of Hobu, Inc. nor the names of its
*       contributors may be used to endorse or promote products derived
*       from this software without specific prior written permission.
*
* THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
* "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
* LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS
* FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE
* COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT,
* INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING,
* BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS
* OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED
* AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
* OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT
* OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY
* OF SUCH DAMAGE.
****************************************************************************/

#include <stdio.h>
#include <iostream>
#include <string>
#include <mutex>

#include "io_pdal_Pipeline.h"
#include "JavaPipeline.hpp"
#include "JavaSetIterator.hpp"
#include "JavaExceptions.hpp"
#include "Accessors.hpp"

using libpdaljava::java_error;
using libpdaljava::MemoryViewInput;
using libpdaljava::PipelineExecutor;
using libpdaljava::PointViewIterator;

using pdal::PointViewSet;
using pdal::PointView;
using pdal::PointViewLess;
using pdal::PointViewPtr;
using pdal::pdal_error;

std::mutex execute_mutex;

/**
 * Thrown when a Java exception is already pending, the pending exception is propagated into the JVM as is.
 */
struct pending_java_exception {};

static void checkPendingException(JNIEnv *env)
{
    if (env->ExceptionCheck())
        throw pending_java_exception();
}

/**
 * Converts io.pdal.PointBuffer objects into MemoryViewInputs, buffers are read in place.
 */
static std::vector<MemoryViewInput> getMemoryViewInputs(JNIEnv *env, jobjectArray inputs)
{
    std::vector<MemoryViewInput> result;
    if (inputs == NULL)
        return result;

    jclass c = env->FindClass("io/pdal/PointBuffer");
    jmethodID midBuffer = env->GetMethodID(c, "buffer", "()Ljava/nio/ByteBuffer;");
    jmethodID midOffset = env->GetMethodID(c, "offset", "()I");
    jmethodID midLength = env->GetMethodID(c, "length", "()I");
    jmethodID midPointSize = env->GetMethodID(c, "pointSize", "()I");
    jmethodID midDimNames = env->GetMethodID(c, "dimNames", "()[Ljava/lang/String;");
    jmethodID midDimTypeNames = env->GetMethodID(c, "dimTypeNames", "()[Ljava/lang/String;");
    jmethodID midDimSizes = env->GetMethodID(c, "dimSizes", "()[J");
    jmethodID midDimOffsets = env->GetMethodID(c, "dimOffsets", "()[J");
    env->DeleteLocalRef(c);

    jsize inputsLength = env->GetArrayLength(inputs);
    for (jsize i = 0; i < inputsLength; i++)
    {
        jobject input = env->GetObjectArrayElement(inputs, i);
        if (input == NULL)
            throw java_error("Pipeline inputs should not contain nulls.");

        jobject buffer = env->CallObjectMethod(input, midBuffer);
        checkPendingException(env);

        char *address = static_cast<char *>(env->GetDirectBufferAddress(buffer));
        if (address == NULL)
            throw java_error("PointBuffer requires a direct ByteBuffer.");

        MemoryViewInput mvi;
        jint offset = env->CallIntMethod(input, midOffset);
        checkPendingException(env);
        mvi.m_base = address + offset;
        mvi.m_count = env->CallIntMethod(input, midLength);
        checkPendingException(env);
        mvi.m_pointSize = env->CallIntMethod(input, midPointSize);
        checkPendingException(env);

        if (offset + mvi.m_count * mvi.m_pointSize > (size_t) env->GetDirectBufferCapacity(buffer))
            throw java_error("PointBuffer points are out of the ByteBuffer capacity.");

        jobjectArray dimNames = reinterpret_cast<jobjectArray>(env->CallObjectMethod(input, midDimNames));
        checkPendingException(env);
        jobjectArray dimTypeNames = reinterpret_cast<jobjectArray>(env->CallObjectMethod(input, midDimTypeNames));
        checkPendingException(env);
        jlongArray dimSizes = reinterpret_cast<jlongArray>(env->CallObjectMethod(input, midDimSizes));
        checkPendingException(env);
        jlongArray dimOffsets = reinterpret_cast<jlongArray>(env->CallObjectMethod(input, midDimOffsets));
        checkPendingException(env);

        jsize dimsLength = env->GetArrayLength(dimNames);
        std::vector<jlong> sizes(dimsLength);
        std::vector<jlong> offsets(dimsLength);
        env->GetLongArrayRegion(dimSizes, 0, dimsLength, sizes.data());
        env->GetLongArrayRegion(dimOffsets, 0, dimsLength, offsets.data());

        for (jsize j = 0; j < dimsLength; j++)
        {
            jstring jname = reinterpret_cast<jstring>(env->GetObjectArrayElement(dimNames, j));
            jstring jtype = reinterpret_cast<jstring>(env->GetObjectArrayElement(dimTypeNames, j));
            std::string name = JavaString(env, jname).str();
            std::string typeName = JavaString(env, jtype).str();
            env->DeleteLocalRef(jname);
            env->DeleteLocalRef(jtype);

            pdal::Dimension::Type type = pdal::Dimension::type(typeName);
            if (type == pdal::Dimension::Type::None || pdal::Dimension::size(type) != (size_t) sizes[j])
                throw java_error("Unsupported type '" + typeName + "' of the dim '" + name + "'.");

            mvi.m_fields.push_back({ name, type, (size_t) offsets[j] });
        }

        env->DeleteLocalRef(dimNames);
        env->DeleteLocalRef(dimTypeNames);
        env->DeleteLocalRef(dimSizes);
        env->DeleteLocalRef(dimOffsets);
        env->DeleteLocalRef(buffer);
        env->DeleteLocalRef(input);

        result.push_back(mvi);
    }

    return result;
}

JNIEXPORT void JNICALL Java_io_pdal_Pipeline_initialize
  (JNIEnv *env, jobject obj, jobjectArray inputs)
{
    jclass c = env->GetObjectClass(obj);
    jfieldID fidJson = env->GetFieldID(c, "json", "Ljava/lang/String;");
    jfieldID fidLogLevel = env->GetFieldID(c, "logLevel", "I");
    jstring json = reinterpret_cast<jstring>(env->GetObjectField(obj, fidJson));
    jint logLevel = env->GetIntField(obj, fidLogLevel);

    if(json == NULL)
    {
        throwInitializationException(env, "Null string passed into the Pipeline constructor.");
    }
    else
    {
        std::string sjson = JavaString(env, json).str();

        try
        {
            setHandle(env, obj, new PipelineExecutor(sjson, logLevel, getMemoryViewInputs(env, inputs)));
        }
        catch (const pdal_error &pe)
        {
            throwInitializationException(env, pe.what());
        }
        catch (const libpdaljava::java_error &je)
        {
            throwInitializationException(env, je.what());
        }
        catch (const pending_java_exception &)
        {
            // the Java exception is already pending
        }
    }
}

JNIEXPORT void JNICALL Java_io_pdal_Pipeline_close
  (JNIEnv *env, jobject obj)
{
    PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
    setHandle<int>(env, obj, 0);
    delete p;
}

JNIEXPORT void JNICALL Java_io_pdal_Pipeline_execute
  (JNIEnv *env, jobject obj)
{
    PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
    try
    {
        std::lock_guard<std::mutex> lock (execute_mutex);
        p->execute();
    }
    catch(const pdal_error &pe)
    {
        throwExecutionException(env, pe.what());
    }
}

JNIEXPORT jstring JNICALL Java_io_pdal_Pipeline_getSrsWKT2
  (JNIEnv *env, jobject obj)
{
    try
    {
        PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
        return env->NewStringUTF(p->getSrsWKT2().c_str());
    }
    catch(const pdal_error &pe)
    {
        return throwExecutionException(env, pe.what());
    }
}

JNIEXPORT jstring JNICALL Java_io_pdal_Pipeline_getPipeline
  (JNIEnv *env, jobject obj)
{
    try
    {
        PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
        return env->NewStringUTF(p->getPipeline().c_str());
    }
    catch(const pdal_error &pe)
    {
        return throwExecutionException(env, pe.what());
    }
}


JNIEXPORT jstring JNICALL Java_io_pdal_Pipeline_getMetadata
  (JNIEnv *env, jobject obj)
{
    try
    {
        PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
        return env->NewStringUTF(p->getMetadata().c_str());
    }
    catch(const pdal_error &pe)
    {
        return throwExecutionException(env, pe.what());
    }
}

JNIEXPORT jstring JNICALL Java_io_pdal_Pipeline_getSchema
  (JNIEnv *env, jobject obj)
{
    try
    {
        PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
        return env->NewStringUTF(p->getSchema().c_str());
    }
    catch(const pdal_error &pe)
    {
        return throwExecutionException(env, pe.what());
    }
}

JNIEXPORT jstring JNICALL Java_io_pdal_Pipeline_getQuickInfo
  (JNIEnv *env, jobject obj)
{
    try
    {
        PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
        return env->NewStringUTF(p->getQuickInfo().c_str());
    }
    catch(const pdal_error &pe)
    {
        return throwExecutionException(env, pe.what());
    }
}

JNIEXPORT jint JNICALL Java_io_pdal_Pipeline_getLogLevelInt
  (JNIEnv *env, jobject obj)
{
    PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
    return p->getLogLevel();
}

JNIEXPORT jobject JNICALL Java_io_pdal_Pipeline_getPointViews
  (JNIEnv *env, jobject obj)
{
    try
    {
        PipelineExecutor *p = getHandle<PipelineExecutor>(env, obj);
        PointViewSet pvset = p->views();

        jclass pviClass = env->FindClass("io/pdal/PointViewIterator");
        jmethodID pviCtor = env->GetMethodID(pviClass, "<init>", "()V");
        jobject pvi = env->NewObject(pviClass, pviCtor);

        PointViewIterator *it = new PointViewIterator(pvset);

        setHandle(env, pvi, it);

        return pvi;
    }
    catch(const libpdaljava::java_error &je)
    {
        return throwExecutionException(env, je.what());
    }
}
