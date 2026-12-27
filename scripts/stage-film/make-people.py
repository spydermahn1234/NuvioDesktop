"""Makes composeApp/src/desktopMain/resources/stage-film/people.onnx (fork:inside-the-video).

From rvm_mobilenetv3_fp32.onnx of https://github.com/PeterL1n/RobustVideoMatting (release v1.0.0, GPL-3.0). Two changes:
- Microsoft's WebGPU add-on (0.6.0, and onnxruntime-webgpu 1.27) answers wrongly for a 3x3 convolution with 171 input
  channels (more than 4, and three over a multiple of four). Those four layers get one empty channel more.
- The weights are kept as half numbers, 7.5 MB in place of 15.
"""
import numpy as np, onnx
from onnx import TensorProto, helper, numpy_helper

model = onnx.load("rvm_mobilenetv3_fp32.onnx")
graph = model.graph
weights = {i.name: i for i in graph.initializer}
for node in list(graph.node):
    if node.op_type != "Conv":
        continue
    w = numpy_helper.to_array(weights[node.input[1]])
    if next(a.i for a in node.attribute if a.name == "group") != 1 or w.shape[1] <= 4 or w.shape[1] % 4 == 0:
        continue
    more = 4 - w.shape[1] % 4
    wide = np.concatenate([w, np.zeros((w.shape[0], more) + w.shape[2:], w.dtype)], 1)
    weights[node.input[1]].CopyFrom(numpy_helper.from_array(wide, node.input[1]))
    even = node.name + "_even"
    graph.initializer.append(numpy_helper.from_array(np.array([0, 0, 0, 0, 0, more, 0, 0], "i8"), even + "_pads"))
    graph.node.insert(list(graph.node).index(node), helper.make_node("Pad", [node.input[0], even + "_pads"], [even], name=even, mode="constant"))
    node.input[0] = even
casts = []
for i in list(graph.initializer):
    a = numpy_helper.to_array(i)
    if a.dtype == np.float32 and a.size > 64:
        graph.initializer.remove(i)
        graph.initializer.append(numpy_helper.from_array(a.astype("f2"), i.name + "_h"))
        casts.append(helper.make_node("Cast", [i.name + "_h"], [i.name], name=i.name + "_cast", to=TensorProto.FLOAT))
for k, node in enumerate(casts):
    graph.node.insert(k, node)
onnx.checker.check_model(model)
onnx.save(model, "people.onnx")
