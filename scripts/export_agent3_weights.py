"""Export Agent 3's PyTorch checkpoint as portable JSON weights."""

import argparse
import json
from pathlib import Path

import torch


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "checkpoint",
        nargs="?",
        type=Path,
        default=Path(r"D:\map_trajectory_fixed_model\agent3\five_second\artifacts\exp_c_curvature050\best.pt"),
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path(__file__).resolve().parents[1] / "backend" / "src" / "main" / "resources" / "model" / "agent3-weights.json",
    )
    args = parser.parse_args()

    checkpoint = torch.load(args.checkpoint, map_location="cpu", weights_only=False)
    state = {
        name: tensor.detach().cpu().reshape(-1).tolist()
        for name, tensor in checkpoint["model_state_dict"].items()
    }
    payload = {
        "model_name": checkpoint["model_name"],
        "model_version": checkpoint["model_version"],
        "data_version": checkpoint["data_version"],
        "position_scale_m": checkpoint["position_scale_m"],
        "supported_config": checkpoint["supported_config"],
        "model_config": checkpoint["model_config"],
        "feature_order": checkpoint["feature_order"],
        "state": state,
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(payload, separators=(",", ":")), encoding="utf-8")
    print(f"Exported {payload['model_name']} to {args.output} ({args.output.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()
