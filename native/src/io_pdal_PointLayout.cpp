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
#include <vector>
#include "io_pdal_PointLayout.h"
#include "JavaPipeline.hpp"
#include "Accessors.hpp"

using pdal::PointLayout;
using pdal::DimTypeList;
using pdal::DimType;

using std::string;

JNIEXPORT jobjectArray JNICALL Java_io_pdal_PointLayout_dimTypes
  (JNIEnv *env, jobject obj)
{
    try
    {
        PointLayout *pl = getHandle<PointLayout>(env, obj);
        DimTypeList dimTypes = pl->dimTypes();

        jclass dtClass = env->FindClass("io/pdal/DimType");
        jmethodID dtCtor = env->GetMethodID(dtClass, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V");

        jobjectArray result = env->NewObjectArray(dimTypes.size(), dtClass, NULL);

        for (long i = 0; i < static_cast<long>(dimTypes.size()); i++)
        {
            auto dt = dimTypes.at(i);
            jstring id = env->NewStringUTF(pl->dimName(dt.m_id).c_str());
            jstring type = env->NewStringUTF(pdal::Dimension::interpretationName(dt.m_type).c_str());
            jobject element = env->NewObject(dtClass, dtCtor, id, type);

            env->SetObjectArrayElement(result, i, element);

            env->DeleteLocalRef(element);
            env->DeleteLocalRef(type);
            env->DeleteLocalRef(id);
        }

        return result;
    }
    catch (...)
    {
        rethrowAsJavaException(env);
        return NULL;
    }
}

JNIEXPORT jobject JNICALL Java_io_pdal_PointLayout_findDimType
  (JNIEnv *env, jobject obj, jstring jstr)
{
    try
    {
        string fid = JavaString(env, jstr).str();
        PointLayout *pl = getHandle<PointLayout>(env, obj);
        DimType dt = pl->findDimType(fid);
        jstring id = env->NewStringUTF(pl->dimName(dt.m_id).c_str());
        jstring type = env->NewStringUTF(pdal::Dimension::interpretationName(dt.m_type).c_str());

        jclass dtClass = env->FindClass("io/pdal/DimType");
        jmethodID dtCtor = env->GetMethodID(dtClass, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V");
        jobject result = env->NewObject(dtClass, dtCtor, id, type);

        return result;
    }
    catch (...)
    {
        rethrowAsJavaException(env);
        return NULL;
    }
}

JNIEXPORT jlong JNICALL Java_io_pdal_PointLayout_dimSize__Ljava_lang_String_2
  (JNIEnv *env, jobject obj, jstring jstr)
{
    try
    {
        string fid = JavaString(env, jstr).str();
        PointLayout *pl = getHandle<PointLayout>(env, obj);

        return pl->dimSize(pl->findDim(fid));
    }
    catch (...)
    {
        rethrowAsJavaException(env);
        return 0;
    }
}

JNIEXPORT jlong JNICALL Java_io_pdal_PointLayout_dimPackedOffset__Ljava_lang_String_2
  (JNIEnv *env, jobject obj, jstring jstr)
{
    try
    {
        string fid = JavaString(env, jstr).str();
        PointLayout *pl = getHandle<PointLayout>(env, obj);
        DimType dimType = pl->findDimType(fid);
        DimTypeList dims = pl->dimTypes();

        auto it = std::find_if(dims.begin(), dims.end(), [&dimType, pl](const DimType& dt) {
            return pl->dimName(dt.m_id) == pl->dimName(dimType.m_id);
        });
        auto index = std::distance(dims.begin(), it);
        long offset = 0;

        for(int i = 0; i < index; i++)
        {
            offset += pl->dimSize(dims.at(i).m_id);
        }

        return offset;
    }
    catch (...)
    {
        rethrowAsJavaException(env);
        return 0;
    }
}

JNIEXPORT jlong JNICALL Java_io_pdal_PointLayout_pointSize
  (JNIEnv *env, jobject obj)
{
    try
    {
        PointLayout *pl = getHandle<PointLayout>(env, obj);
        return pl->pointSize();
    }
    catch (...)
    {
        rethrowAsJavaException(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_io_pdal_PointLayout_close
  (JNIEnv *env, jobject obj)
{
    // A bit unclear why we can't remove this pointer, probably wrapping here makes sense as well
    // PointLayout *pl = getHandle<PointLayout>(env, obj);
    releaseHandle<PointLayout>(env, obj);
    // delete pl;
}
