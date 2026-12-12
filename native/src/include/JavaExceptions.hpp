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

#pragma once

#include <jni.h>
#include <stdexcept>
#include <string>

#ifndef _JAVAEXCEPTIONS_H_INCLUDED_
#define _JAVAEXCEPTIONS_H_INCLUDED_

namespace libpdaljava
{
/**
 * Thrown when a Java exception is already pending, the pending exception is propagated into the JVM as is.
 */
struct pending_java_exception {};

/**
 * Thrown when a native object is accessed after it was closed, becomes java.lang.IllegalStateException.
 */
class closed_handle_error : public std::runtime_error
{
public:
    inline closed_handle_error(std::string const& msg) : std::runtime_error(msg)
        {}
};

/**
 * Thrown when an iterator has no more elements, becomes java.util.NoSuchElementException.
 */
class no_such_element_error : public std::runtime_error
{
public:
    inline no_such_element_error(std::string const& msg) : std::runtime_error(msg)
        {}
};
}

jstring throwInitializationException(JNIEnv *env, const char *message);

jstring throwExecutionException(JNIEnv *env, const char *message);

/**
 * Throws pending_java_exception if a Java exception is pending.
 */
void checkPendingException(JNIEnv *env);

/**
 * Converts the C++ exception that is currently being handled into a pending Java exception,
 * should be called only from a catch block. Exceptions not handled explicitly become exceptionClass.
 */
void rethrowAsJavaException(JNIEnv *env, const char *exceptionClass = "io/pdal/ExecutionException");

#endif
