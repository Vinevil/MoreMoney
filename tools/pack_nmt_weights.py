"""Pack pre-exported Xenova INT8 Marian graphs without changing their numerical weights."""

import argparse
import gzip
import hashlib
from pathlib import Path
import shutil
import tempfile

import onnx
from onnx.external_data_helper import set_external_data


def initializers(graph):
    yield from graph.initializer
    for node in graph.node:
        for attribute in node.attribute:
            if attribute.type == onnx.AttributeProto.GRAPH:
                yield from initializers(attribute.g)
            elif attribute.type == onnx.AttributeProto.GRAPHS:
                for subgraph in attribute.graphs:
                    yield from initializers(subgraph)


def pack(source, destination):
    offsets = {}
    with tempfile.TemporaryFile() as weights:
        for name in ("encoder.onnx", "decoder.onnx"):
            model = onnx.load(source / name)
            for tensor in initializers(model.graph):
                raw = tensor.raw_data
                if len(raw) < 1024:
                    continue
                signature = hashlib.sha256(raw).digest()
                if signature not in offsets:
                    weights.write(bytes(-weights.tell() % 64))
                    offsets[signature] = weights.tell()
                    weights.write(raw)
                set_external_data(tensor, "weights.bin", offset=offsets[signature], length=len(raw))
                tensor.ClearField("raw_data")
                tensor.data_location = onnx.TensorProto.EXTERNAL
            (destination / name).write_bytes(model.SerializeToString())

        weights.seek(0)
        # Android asset packaging expands files ending in .gz. Preserve the compressed payload.
        with (destination / "weights.nmt").open("wb") as output:
            with gzip.GzipFile(filename="", mode="wb", fileobj=output, mtime=0) as archive:
                shutil.copyfileobj(weights, archive, length=1024 * 1024)
        length = weights.tell()
        weights.seek(0)
        weight_hash = hashlib.file_digest(weights, "sha256").hexdigest()

    names = ("encoder.onnx", "decoder.onnx", "source.spm", "target.spm", "vocab.json", "config.json", "generation_config.json")
    properties = ["format=1", f"weights.bin.size={length}", f"weights.bin.sha256={weight_hash}"]
    for name in names:
        payload = (destination / name).read_bytes()
        properties.extend((f"{name}.size={len(payload)}", f"{name}.sha256={hashlib.sha256(payload).hexdigest()}"))
    (destination / "model.properties").write_text("\n".join(properties) + "\n", encoding="ascii", newline="\n")
    print(destination, f"{length:,} uncompressed weight bytes", f"{(destination / 'weights.nmt').stat().st_size:,} packed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Directory containing original ONNX pairs in zh_en and en_zh")
    parser.add_argument("destination", type=Path, help="APK NMT assets directory containing matching tokenizer files")
    args = parser.parse_args()
    for direction in ("zh_en", "en_zh"):
        pack(args.source / direction, args.destination / direction)
