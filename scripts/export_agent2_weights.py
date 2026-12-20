"""Export the trained Agent 2 checkpoint as portable JSON weights."""

import json
from pathlib import Path

import torch


source = Path(r"D:\map_trajectory_fixed_model\agent2\artifacts\bigru_variable\bigru_variable_best.pt")
target = Path(__file__).resolve().parents[1] / "backend" / "src" / "main" / "resources" / "model" / "agent2-weights.json"
checkpoint = torch.load(source, map_location="cpu", weights_only=False)
state = {name: tensor.detach().cpu().reshape(-1).tolist() for name, tensor in checkpoint["model_state_dict"].items()}
payload = {
    "model_name": checkpoint["model_name"],
    "model_version": checkpoint["model_version"],
    "position_scale_m": checkpoint["position_scale_m"],
    "supported_config": checkpoint["supported_config"],
    "model_config": checkpoint["model_config"],
    "state": state,
}
target.parent.mkdir(parents=True, exist_ok=True)
target.write_text(json.dumps(payload, separators=(",", ":")), encoding="utf-8")
print(f"Exported {payload['model_name']} ({target.stat().st_size:,} bytes) to {target}")
