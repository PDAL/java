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

#include <iostream>
#include <string>
#include "JavaPipeline.hpp"
#include "JavaExceptions.hpp"

#ifndef _JAVATRIANGULARITERATOR_H_INCLUDED_
#define _JAVATRIANGULARITERATOR_H_INCLUDED_

using pdal::Triangle;
using pdal::TriangularMesh;
using pdal::PointId;
using pdal::PointViewPtr;

namespace libpdaljava
{
/**
 * Iterates over a TriangularMesh with no copying; the mesh is owned by the PointView,
 * so the iterator keeps the PointView alive.
 */
class TriangularMeshIterator {
public:
    TriangularMeshIterator(PointViewPtr view, const TriangularMesh *mesh)
        : m_view{view}, m_mesh{mesh}, curr_pos{0}
    { }
    bool hasNext() const {
        return curr_pos < m_mesh->size();
    }
    const Triangle& next() {
        if(!hasNext())
            throw no_such_element_error("Iterator is out of bounds");

        return (*m_mesh)[curr_pos++];
    }
    size_t size() const {
        return m_mesh->size();
    }
    const Triangle& get(PointId id) const {
        if(id >= m_mesh->size())
            throw java_error("Triangle index " + std::to_string(id) + " is out of bounds (size " + std::to_string(m_mesh->size()) + ").");

        return (*m_mesh)[id];
    }

private:
    PointViewPtr m_view;
    const TriangularMesh *m_mesh;
    size_t curr_pos;
};

}
#endif
