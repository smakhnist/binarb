// SPDX-License-Identifier: GPL-3.0

pragma solidity >=0.8.7;


interface IERC20 {
    function transfer(address recipient, uint256 amount) external returns (bool);
    function approve(address spender, uint value) external returns (bool);
    function allowance(address owner, address spender) external view returns (uint);
    function balanceOf(address owner) external view returns (uint);
}


interface Chi {
    function freeUpTo(uint256 value) external;
}

interface IDexRouter {
    function getAmountOut(uint amountIn, uint reserveIn, uint reserveOut) external pure returns (uint amountOut);
    function getAmountIn(uint amountOut, uint reserveIn, uint reserveOut) external pure returns (uint amountIn);
    function getAmountsOut(uint amountIn, address[] calldata path) external view returns (uint[] memory amounts);
    function getAmountsIn(uint amountOut, address[] calldata path) external view returns (uint[] memory amounts);
}

interface Pair {
    event Approval(address indexed owner, address indexed spender, uint value);
    event Transfer(address indexed from, address indexed to, uint value);

    function name() external pure returns (string memory);
    function symbol() external pure returns (string memory);
    function decimals() external pure returns (uint8);
    function totalSupply() external view returns (uint);
    function balanceOf(address owner) external view returns (uint);
    function allowance(address owner, address spender) external view returns (uint);

    function approve(address spender, uint value) external returns (bool);
    function transfer(address to, uint value) external returns (bool);
    function transferFrom(address from, address to, uint value) external returns (bool);

    function DOMAIN_SEPARATOR() external view returns (bytes32);
    function PERMIT_TYPEHASH() external pure returns (bytes32);
    function nonces(address owner) external view returns (uint);

    function permit(address owner, address spender, uint value, uint deadline, uint8 v, bytes32 r, bytes32 s) external;

    event Mint(address indexed sender, uint amount0, uint amount1);
    event Burn(address indexed sender, uint amount0, uint amount1, address indexed to);
    event Swap(
        address indexed sender,
        uint amount0In,
        uint amount1In,
        uint amount0Out,
        uint amount1Out,
        address indexed to
    );
    event Sync(uint112 reserve0, uint112 reserve1);

    function MINIMUM_LIQUIDITY() external pure returns (uint);
    function factory() external view returns (address);
    function token0() external view returns (address);
    function token1() external view returns (address);
    function getReserves() external view returns (uint112 reserve0, uint112 reserve1, uint32 blockTimestampLast);
    function price0CumulativeLast() external view returns (uint);
    function price1CumulativeLast() external view returns (uint);
    function kLast() external view returns (uint);

    function mint(address to) external returns (uint liquidity);
    function burn(address to) external returns (uint amount0, uint amount1);
    function swap(uint amount0Out, uint amount1Out, address to, bytes calldata data) external;
    function skim(address to) external;
    function sync() external;

    function initialize(address, address) external;
}

library SafeMath {
    function add(uint x, uint y) internal pure returns (uint z) {
        require((z = x + y) >= x, 'ds-math-add-overflow');
    }

    function sub(uint x, uint y) internal pure returns (uint z) {
        require((z = x - y) <= x, 'ds-math-sub-underflow');
    }

    function mul(uint x, uint y) internal pure returns (uint z) {
        require(y == 0 || (z = x * y) / y == x, 'ds-math-mul-overflow');
    }
}

contract SwapContract {
    using SafeMath for uint;

    Chi constant private chi = Chi(0x0000000000004946c0e9F43F4Dee607b0eF1fA1c);

    address owner;
    constructor () {
        owner = msg.sender;
    }

    modifier discountCHI {
        uint256 gasStart = gasleft();

        _;

        uint256 gasSpent = 21000 + gasStart - gasleft() + 16 * msg.data.length;
        chi.freeUpTo((gasSpent + 14154) / 41947);
    }

    function s(uint amountIn,
        uint amountOutMin,
        address[] calldata path,
        address[] calldata pairs,
        uint[] calldata fees,
        uint[] calldata feeBases) external virtual{
        require(msg.sender == owner, "not owner.");
        uint[] memory amounts = getAmountsOut(amountIn, path, pairs, fees, feeBases);
        require(amounts[amounts.length - 1] >= amountOutMin, 'INSUFFICIENT_OUTPUT_AMOUNT');
        safeTransfer(
            path[0], pairs[0], amounts[0]
        );
        _swap(amounts, path, pairs);
    }

    function sTF(uint amountIn,
        uint amountOutMin,
        address[] calldata path,
        address[] calldata pairs,
        uint[] calldata fees,
        uint[] calldata feeBases) external virtual{
        require(msg.sender == owner, "not owner.");
        safeTransfer(
            path[0], pairs[0], amountIn
        );
        uint balanceBefore = IERC20(path[path.length - 1]).balanceOf(address(this));
        _swapSupportingFeeOnTransferTokens(path, pairs, fees, feeBases);
        require(
            IERC20(path[path.length - 1]).balanceOf(address(this)).sub(balanceBefore) >= amountOutMin,
            'INSUFFICIENT_OUTPUT_AMOUNT'
        );
    }

    function sCH(uint amountIn,
        uint amountOutMin,
        address[] calldata path,
        address[] calldata pairs,
        uint[] calldata fees,
        uint[] calldata feeBases) external virtual discountCHI{
        require(msg.sender == owner, "not owner.");

        uint[] memory amounts = getAmountsOut(amountIn, path, pairs, fees, feeBases);
        require(amounts[amounts.length - 1] >= amountOutMin, 'INSUFFICIENT_OUTPUT_AMOUNT');
        safeTransfer(
            path[0], pairs[0], amounts[0]
        );
        _swap(amounts, path, pairs);

    }

    function sTFCH(uint amountIn,
        uint amountOutMin,
        address[] calldata path,
        address[] calldata pairs,
        uint[] calldata fees,
        uint[] calldata feeBases) external virtual discountCHI{
        require(msg.sender == owner, "not owner.");

        safeTransfer(
            path[0], pairs[0], amountIn
        );
        uint balanceBefore = IERC20(path[path.length - 1]).balanceOf(address(this));
        _swapSupportingFeeOnTransferTokens(path, pairs, fees, feeBases);
        require(
            IERC20(path[path.length - 1]).balanceOf(address(this)).sub(balanceBefore) >= amountOutMin,
            'INSUFFICIENT_OUTPUT_AMOUNT'
        );
    }

    function _swap(uint[] memory amounts, address[] memory path, address[] memory pairs) internal virtual {
        address _to = address(this);
        for (uint i; i < path.length - 1; i++) {
            (address input, address output) = (path[i], path[i + 1]);
            (address token0,) = sortTokens(input, output);
            uint amountOut = amounts[i + 1];
            (uint amount0Out, uint amount1Out) = input == token0 ? (uint(0), amountOut) : (amountOut, uint(0));
            address to = i < path.length - 2 ? pairs[i + 1] : _to;
            Pair(pairs[i]).swap(
                amount0Out, amount1Out, to, new bytes(0)
            );
        }
    }

    function _swapSupportingFeeOnTransferTokens(address[] memory path, address[] memory pairs, uint[] memory fees, uint[] memory feeBases) internal virtual {
        for (uint i; i < path.length - 1; i++) {
            (address input, address output) = (path[i], path[i + 1]);
            (address token0,) = sortTokens(input, output);
            Pair pair = Pair(pairs[i]);
            uint amountInput;
            uint amountOutput;
            { // scope to avoid stack too deep errors
                (uint reserve0, uint reserve1, ) = pair.getReserves();
                (uint reserveInput, uint reserveOutput) = input == token0 ? (reserve0, reserve1) : (reserve1, reserve0);
                (uint dexFee, uint dexFeeBase) = (fees[i], feeBases[i]);
                amountInput = IERC20(input).balanceOf(address(pair)).sub(reserveInput);
                amountOutput = getAmountOut(amountInput, reserveInput, reserveOutput, dexFee, dexFeeBase);
            }
            (uint amount0Out, uint amount1Out) = input == token0 ? (uint(0), amountOutput) : (amountOutput, uint(0));
            address to = i < path.length - 2 ? pairs[i + 1] : address(this);
            pair.swap(amount0Out, amount1Out, to, new bytes(0));
        }
    }

    function sortTokens(address tokenA, address tokenB) internal pure returns (address token0, address token1) {
        require(tokenA != tokenB, 'IDENTICAL_ADDRESSES');
        (token0, token1) = tokenA < tokenB ? (tokenA, tokenB) : (tokenB, tokenA);
        require(token0 != address(0), 'ZERO_ADDRESS');
    }

    // performs chained getAmountOut calculations on any number of pairs
    function getAmountsOut(uint amountIn, address[] memory path, address[] memory pairs, uint[] memory fees, uint[] memory feeBases) internal view returns (uint[] memory amounts) {
        require(path.length >= 2, 'INVALID_PATH');
        amounts = new uint[](path.length);
        amounts[0] = amountIn;
        for (uint i; i < path.length - 1; i++) {
            (uint reserveIn, uint reserveOut) = getReserves(pairs[i], path[i], path[i + 1]);
            amounts[i + 1] = getAmountOut(amounts[i], reserveIn, reserveOut, fees[i], feeBases[i]);
        }
    }


    function getAmountOut(uint amountIn, uint reserveIn, uint reserveOut, uint fee, uint feeBase) internal pure returns (uint amountOut) {
        require(amountIn > 0, 'INSUFFICIENT_INPUT_AMOUNT');
        require(reserveIn > 0 && reserveOut > 0, 'INSUFFICIENT_LIQUIDITY');
        uint amountInWithFee = amountIn.mul(fee);
        uint numerator = amountInWithFee.mul(reserveOut);
        uint denominator = reserveIn.mul(feeBase).add(amountInWithFee);
        amountOut = numerator / denominator;
    }

    function safeTransfer(address token, address to, uint value) internal {
        // bytes4(keccak256(bytes('transfer(address,uint256)')));
        (bool success, bytes memory data) = token.call(abi.encodeWithSelector(0xa9059cbb, to, value));
        require(success && (data.length == 0 || abi.decode(data, (bool))), 'TransferHelper: TRANSFER_FAILED');
    }

    // fetches and sorts the reserves for a pair
    function getReserves(address pair, address tokenA, address tokenB) internal view returns (uint reserveA, uint reserveB) {
        (address token0,) = sortTokens(tokenA, tokenB);
        (uint reserve0, uint reserve1,) = Pair(pair).getReserves();
        (reserveA, reserveB) = tokenA == token0 ? (reserve0, reserve1) : (reserve1, reserve0);
    }

    function withdraw(address tokenid, uint256 amount) external {
        require(msg.sender == owner, "not owner.");
        IERC20 tokenContract = IERC20(address(tokenid));
        tokenContract.transfer(msg.sender, amount);
    }

    function withdrawAll(address tokenid) external {
        require(msg.sender == owner, "not owner.");
        IERC20 tokenContract = IERC20(address(tokenid));
        uint balance = tokenContract.balanceOf(address(this));
        tokenContract.transfer(msg.sender, balance);
    }

    function transfer(address tokenid, address recipient, uint256 amount) external {
        require(msg.sender == owner, "not owner.");
        IERC20 tokenContract = IERC20(address(tokenid));
        tokenContract.transfer(recipient, amount);
    }

}
