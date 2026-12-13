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

#include <jni.h>
#include <string>

#include "JavaExceptions.hpp"

#ifndef _ACCESSORS_H_INCLUDED_
#define _ACCESSORS_H_INCLUDED_

jfieldID getHandleField(JNIEnv *, jobject);

/**
 * Returns the native object pointer, throws closed_handle_error if the object is already closed.
 */
template <typename T>
T *getHandle(JNIEnv *env, jobject obj)
{
    jlong handle = env->GetLongField(obj, getHandleField(env, obj));
    if (handle == 0)
        throw libpdaljava::closed_handle_error("Native object is already closed.");
    return reinterpret_cast<T *>(handle);
}

/**
 * Returns the native object pointer (NULL if the object is already closed) and resets the handle.
 */
template <typename T>
T *releaseHandle(JNIEnv *env, jobject obj)
{
    jfieldID fid = getHandleField(env, obj);
    jlong handle = env->GetLongField(obj, fid);
    env->SetLongField(obj, fid, 0);
    return reinterpret_cast<T *>(handle);
}

template <typename T>
void setHandle(JNIEnv *env, jobject obj, T *t)
{
    jlong handle = reinterpret_cast<jlong>(t);
    env->SetLongField(obj, getHandleField(env, obj), handle);
}

/**
 * Java String UTF chars holder, releases chars acquired via GetStringUTFChars on destruction
 */
class JavaString
{
public:
    JavaString(JNIEnv *env, jstring jstr)
        : m_env(env), m_jstr(jstr), m_chars(jstr == NULL ? NULL : env->GetStringUTFChars(jstr, 0))
    { }
    ~JavaString()
    {
        if (m_chars != NULL)
            m_env->ReleaseStringUTFChars(m_jstr, m_chars);
    }
    JavaString(const JavaString&) = delete;
    JavaString& operator=(const JavaString&) = delete;

    std::string str() const { return m_chars == NULL ? std::string() : std::string(m_chars); }

private:
    JNIEnv *m_env;
    jstring m_jstr;
    const char *m_chars;
};
#endif
