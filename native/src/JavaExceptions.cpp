/******************************************************************************
* Copyright (c) 2020, hobu Inc.  (info@hobu.co)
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

#include "JavaExceptions.hpp"

static void throwJavaException(JNIEnv *env, const char *exceptionClass, const char *message)
{
    jclass Exception = env->FindClass(exceptionClass);
    env->ThrowNew(Exception, message);
    env->DeleteLocalRef(Exception);
}

// no JNI calls (except a few cleanup ones) are allowed while the exception is pending,
// so these functions return NULL, the return value is ignored by the JVM
jstring throwInitializationException(JNIEnv *env, const char *message)
{
    throwJavaException(env, "io/pdal/InitializationException", message);
    return NULL;
}

jstring throwExecutionException(JNIEnv *env, const char *message)
{
    throwJavaException(env, "io/pdal/ExecutionException", message);
    return NULL;
}

void checkPendingException(JNIEnv *env)
{
    if (env->ExceptionCheck())
        throw libpdaljava::pending_java_exception();
}

void rethrowAsJavaException(JNIEnv *env, const char *exceptionClass)
{
    // C++ exceptions should never cross the JNI boundary, that terminates the JVM
    try
    {
        throw;
    }
    catch (const libpdaljava::pending_java_exception &)
    {
        // the Java exception is already pending
    }
    catch (const libpdaljava::closed_handle_error &e)
    {
        throwJavaException(env, "java/lang/IllegalStateException", e.what());
    }
    catch (const libpdaljava::no_such_element_error &e)
    {
        throwJavaException(env, "java/util/NoSuchElementException", e.what());
    }
    catch (const std::exception &e)
    {
        throwJavaException(env, exceptionClass, e.what());
    }
    catch (...)
    {
        throwJavaException(env, exceptionClass, "Unknown native exception.");
    }
}
