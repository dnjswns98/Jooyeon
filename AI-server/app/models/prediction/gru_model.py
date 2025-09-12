import torch
from torch import nn
from typing import Tuple


class MultiStockGRUReturns(nn.Module):
    """
    GRU 기반 주식 수익률 예측 모델
    
    train_code.py에서 학습된 모델과 동일한 구조:
    - Bidirectional GRU with dropout
    - Layer normalization
    - Multi-stock returns prediction
    """
    
    def __init__(self, input_size: int, hidden_size: int, num_layers: int, output_size: int,
                 dropout_prob: float = 0.2, bidirectional: bool = True):
        super().__init__()
        self.hidden_size = hidden_size
        self.num_layers = num_layers
        self.num_directions = 2 if bidirectional else 1

        self.gru = nn.GRU(
            input_size,
            hidden_size,
            num_layers,
            batch_first=True,
            dropout=dropout_prob if num_layers > 1 else 0,
            bidirectional=bidirectional
        )
        
        # 추가 정규화 레이어
        self.layer_norm = nn.LayerNorm(hidden_size * self.num_directions)
        self.dropout = nn.Dropout(dropout_prob)
        
        # 양방향 GRU의 출력은 (hidden_size * 2)
        self.fc = nn.Linear(hidden_size * self.num_directions, output_size)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        """
        Forward pass
        
        Args:
            x: Input tensor of shape (batch_size, seq_length, input_size)
            
        Returns:
            Tensor of shape (batch_size, output_size)
        """
        h0 = torch.zeros(
            self.num_layers * self.num_directions, 
            x.size(0), 
            self.hidden_size, 
            device=x.device, 
            dtype=x.dtype
        )
        
        out, _ = self.gru(x, h0)
        
        # 마지막 시점의 출력에 정규화와 드롭아웃 적용
        last_output = out[:, -1, :]
        last_output = self.layer_norm(last_output)
        last_output = self.dropout(last_output)
        
        return self.fc(last_output)

    def get_model_info(self) -> dict:
        """모델 정보 반환"""
        return {
            "model_type": "MultiStockGRUReturns",
            "hidden_size": self.hidden_size,
            "num_layers": self.num_layers,
            "bidirectional": self.num_directions == 2,
            "total_params": sum(p.numel() for p in self.parameters()),
            "trainable_params": sum(p.numel() for p in self.parameters() if p.requires_grad)
        }


def create_model_from_config(config: dict) -> MultiStockGRUReturns:
    """
    설정 딕셔너리로부터 모델 생성
    
    Args:
        config: 모델 설정 딕셔너리 (config.joblib에서 로드됨)
        
    Returns:
        초기화된 GRU 모델
    """
    return MultiStockGRUReturns(
        input_size=config['input_size'],
        hidden_size=config['hidden_size'],
        num_layers=config['num_layers'],
        output_size=config['output_size'],
        dropout_prob=config.get('dropout_prob', 0.2),
        bidirectional=config.get('bidirectional', True)
    )